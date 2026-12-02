package streamflix;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import weka.classifiers.evaluation.Evaluation;
import weka.classifiers.trees.J48;
import weka.core.Instance;
import weka.core.Instances;

/**
 * Aplicacion web local de StreamFlix, estilo Netflix.
 *
 * Usa solo el JDK (com.sun.net.httpserver) y reutiliza las clases existentes.
 * No cambia el modelo: ArbolDecision, Recomendador y PracticaJ48 siguen siendo
 * la fuente de la logica. Los CSV se editan en data/ y se recargan despues de
 * cada cambio para que las recomendaciones se adapten de verdad.
 */
public final class ServidorWeb {
    private static final int PUERTO = 8080;

    /**
     * El experimento J48 usa siempre las 1000 interacciones originales. Las
     * filas nuevas del website (id > 1000) sirven para recomendar, pero no
     * entran en la evaluacion academica: asi las cifras no cambian cuando un
     * perfil guarda una pelicula en Mi lista o marca "Ya la vi".
     */
    private static final int FILAS_J48_ORIGINALES = 1000;

    private final Path carpeta;
    private final Object cerrojo = new Object();
    private final List<Usuario> usuarios = new ArrayList<>();
    private final List<Pelicula> peliculas = new ArrayList<>();
    private final List<Interaccion> interacciones = new ArrayList<>();
    private final List<Preferencias> preferencias = new ArrayList<>();
    private final Map<Integer, String> nombres = new LinkedHashMap<>();

    private RepositorioStreamFlix repositorio;
    private ModeloJ48 modelo;

    private ServidorWeb(Path carpeta) throws Exception {
        this.carpeta = carpeta;
        Files.createDirectories(carpeta);
        recargar();
    }

    public static void main(String[] args) throws Exception {
        Path carpeta = args.length > 0 ? Paths.get(args[0]) : Paths.get("data");
        ServidorWeb servidor = new ServidorWeb(carpeta);

        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", PUERTO), 0);
        http.createContext("/", servidor::atender);
        http.setExecutor(Executors.newFixedThreadPool(4));
        http.start();

        System.out.println("StreamFlix web en http://localhost:" + PUERTO);
        System.out.println("CSV en " + carpeta.toAbsolutePath());
        System.out.println("Ctrl+C para detener el servidor");
    }

    // ------------------------------------------------------------------
    // Estado y modelo
    // ------------------------------------------------------------------

    private void recargar() throws Exception {
        RepositorioStreamFlix cargo = new RepositorioStreamFlix();
        cargo.cargarTodo(carpeta);

        usuarios.clear();
        usuarios.addAll(cargo.getUsuarios());
        peliculas.clear();
        peliculas.addAll(cargo.getPeliculas());
        interacciones.clear();
        interacciones.addAll(cargo.getInteracciones());
        preferencias.clear();
        preferencias.addAll(cargo.getPreferencias());
        repositorio = cargo;
        cargarNombres();
        construirModelo();
    }

    private void cargarNombres() throws Exception {
        nombres.clear();
        Path archivo = carpeta.resolve("perfiles_web.csv");
        if (!Files.isRegularFile(archivo)) return;
        for (String linea : Files.readAllLines(archivo, StandardCharsets.UTF_8)) {
            if (linea.trim().isEmpty() || linea.startsWith("#")) continue;
            String[] partes = linea.split(";", -1);
            if (partes.length < 2) continue;
            try {
                nombres.put(Integer.parseInt(partes[0].trim()), partes[1].trim());
            } catch (NumberFormatException ignorado) {
                // Se ignora una fila invalida del archivo derivado.
            }
        }
    }

    private void guardarNombres() throws Exception {
        StringBuilder b = new StringBuilder("# id_usuario;nombre\n");
        for (Map.Entry<Integer, String> entry : nombres.entrySet()) {
            b.append(entry.getKey()).append(';').append(entry.getValue()).append('\n');
        }
        Files.write(carpeta.resolve("perfiles_web.csv"),
                b.toString().getBytes(StandardCharsets.UTF_8));
    }

    private void construirModelo() throws Exception {
        ModeloJ48 nuevo = new ModeloJ48();
        Set<Integer> ids = new TreeSet<>();
        for (int id = 1; id <= PracticaJ48.TAMANO_ENTRENAMIENTO; id++) ids.add(id);

        List<String[]> filas = new ArrayList<>();
        for (String[] fila : PracticaJ48.crearInteracciones(carpeta, ids)) {
            if (Integer.parseInt(fila[0]) <= FILAS_J48_ORIGINALES) filas.add(fila);
        }
        PracticaJ48.Division division = PracticaJ48.dividir(filas);
        if (!division.entrenamiento.isEmpty() && !division.prueba.isEmpty()) {
            nuevo.tren = PracticaJ48.crearInstances(division.entrenamiento);
            Instances prueba = PracticaJ48.crearInstances(division.prueba);
            nuevo.j48 = PracticaJ48.crearJ48Guiado();
            nuevo.j48.buildClassifier(nuevo.tren);
            nuevo.arbol = nuevo.j48.toString();
            nuevo.nodos = (int) nuevo.j48.measureTreeSize();
            nuevo.hojas = (int) nuevo.j48.measureNumLeaves();
            nuevo.profundidad = PracticaJ48.profundidadArbol(nuevo.arbol);

            Evaluation evaluacion = new Evaluation(nuevo.tren);
            evaluacion.evaluateModel(nuevo.j48, prueba);
            int indicePositivo = nuevo.tren.classAttribute()
                    .indexOfValue(PracticaJ48.RECOMENDAR);
            nuevo.aciertos = (int) evaluacion.correct();
            nuevo.total = (int) evaluacion.numInstances();
            nuevo.accuracy = evaluacion.pctCorrect() / 100.0;
            nuevo.precision = evaluacion.precision(indicePositivo);
            nuevo.recall = evaluacion.recall(indicePositivo);
            nuevo.f1 = evaluacion.fMeasure(indicePositivo);
        }
        modelo = nuevo;
    }

    private static final class ModeloJ48 {
        Instances tren;
        J48 j48;
        String arbol = "";
        int nodos;
        int hojas;
        int profundidad;
        int aciertos;
        int total;
        double accuracy;
        double precision;
        double recall;
        double f1;
    }

    // ------------------------------------------------------------------
    // HTTP
    // ------------------------------------------------------------------

    private void atender(HttpExchange exchange) throws IOException {
        try {
            String metodo = exchange.getRequestMethod();
            String ruta = exchange.getRequestURI().getPath();
            String cadena = exchange.getRequestURI().getRawQuery();
            String cuerpo = new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);

            if (metodo.equals("GET") && !ruta.startsWith("/api/")) {
                servirArchivo(exchange, ruta);
                return;
            }

            Map<String, String> parametros = new LinkedHashMap<>();
            parametros.putAll(formulario(cadena == null ? "" : cadena));
            parametros.putAll(formulario(cuerpo));

            synchronized (cerrojo) {
                String respuesta = enrutar(metodo, ruta, parametros);
                responder(exchange, 200, respuesta, "application/json; charset=utf-8");
            }
        } catch (Exception error) {
            String mensaje = error.getMessage();
            if (mensaje == null || mensaje.trim().isEmpty()) {
                mensaje = error.getClass().getSimpleName();
            }
            responder(exchange, 400,
                    "{\"error\":" + j(mensaje) + "}",
                    "application/json; charset=utf-8");
        }
    }

    private String enrutar(String metodo, String ruta, Map<String, String> p)
            throws Exception {
        if (metodo.equals("GET") && ruta.equals("/api/estado")) return estadoJson();
        if (metodo.equals("GET") && ruta.equals("/api/usuarios")) return usuariosJson();
        if (metodo.equals("GET") && ruta.equals("/api/peliculas")) return peliculasJson();
        if (metodo.equals("GET") && ruta.equals("/api/interacciones")) return interaccionesJson();
        if (metodo.equals("GET") && ruta.equals("/api/preferencias")) return preferenciasJson();
        if (metodo.equals("GET") && ruta.equals("/api/sugerencias")) return sugerenciasJson(p);
        if (metodo.equals("POST") && ruta.equals("/api/recomendar")) return recomendarJson(p);
        if (metodo.equals("POST") && ruta.equals("/api/j48")) return j48Json(p);

        // Endpoints de la aplicacion tipo Netflix.
        if (metodo.equals("POST") && ruta.equals("/api/registrar")) return registrarJson(p);
        if (metodo.equals("GET") && ruta.equals("/api/perfil")) return perfilJson(p);
        if (metodo.equals("GET") && ruta.equals("/api/catalogo")) return catalogoJson(p);
        if (metodo.equals("GET") && ruta.equals("/api/pelicula")) return peliculaJson(p);
        if (metodo.equals("GET") && ruta.equals("/api/populares")) return popularesJson(p);
        if (metodo.equals("GET") && ruta.equals("/api/recomendadas")) return recomendadasJson(p);
        if (metodo.equals("POST") && ruta.equals("/api/ver")) return verJson(p);
        if (metodo.equals("GET") && ruta.equals("/api/historial")) return historialJson(p);
        if (metodo.equals("GET") && ruta.equals("/api/favoritos")) return favoritosJson(p);
        if (metodo.equals("POST") && ruta.equals("/api/favorito")) return favoritoJson(p);

        // CRUD antiguo: se conserva para las pruebas de auditoria del proyecto.
        if (metodo.equals("POST") && ruta.equals("/api/usuario/guardar")) {
            guardarUsuario(p);
            return ok();
        }
        if (metodo.equals("POST") && ruta.equals("/api/usuario/eliminar")) {
            eliminarUsuario(entero(p, "id"));
            return ok();
        }
        if (metodo.equals("POST") && ruta.equals("/api/pelicula/guardar")) {
            guardarPelicula(p);
            return ok();
        }
        if (metodo.equals("POST") && ruta.equals("/api/pelicula/eliminar")) {
            eliminarPelicula(entero(p, "id"));
            return ok();
        }
        if (metodo.equals("POST") && ruta.equals("/api/interaccion/guardar")) {
            guardarInteraccion(p);
            return ok();
        }
        if (metodo.equals("POST") && ruta.equals("/api/interaccion/eliminar")) {
            eliminarInteraccion(entero(p, "id"));
            return ok();
        }
        if (metodo.equals("POST") && ruta.equals("/api/reset")) {
            restablecer();
            return ok();
        }
        throw new IllegalArgumentException("Ruta no encontrada: " + ruta);
    }

    private void servirArchivo(HttpExchange exchange, String ruta) throws IOException {
        String nombre = ruta.equals("/") ? "index.html" : ruta.substring(1);
        if (!nombre.matches("[A-Za-z0-9._-]+")) {
            responder(exchange, 404, "No encontrado", "text/plain; charset=utf-8");
            return;
        }
        Path archivo = Paths.get("web", nombre);
        if (!Files.isRegularFile(archivo)) {
            responder(exchange, 404, "No encontrado", "text/plain; charset=utf-8");
            return;
        }
        String tipo = "text/plain; charset=utf-8";
        if (nombre.endsWith(".html")) tipo = "text/html; charset=utf-8";
        if (nombre.endsWith(".js")) tipo = "text/javascript; charset=utf-8";
        if (nombre.endsWith(".css")) tipo = "text/css; charset=utf-8";
        responder(exchange, 200,
                new String(Files.readAllBytes(archivo), StandardCharsets.UTF_8), tipo);
    }

    private static void responder(HttpExchange exchange, int codigo, String cuerpo,
                                   String tipo) throws IOException {
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", tipo);
        exchange.sendResponseHeaders(codigo, bytes.length);
        try (OutputStream salida = exchange.getResponseBody()) {
            salida.write(bytes);
        }
    }

    private static Map<String, String> formulario(String texto) {
        Map<String, String> datos = new LinkedHashMap<>();
        if (texto == null || texto.isEmpty()) return datos;
        for (String parte : texto.split("&")) {
            if (parte.isEmpty()) continue;
            int igual = parte.indexOf('=');
            String clave = igual < 0 ? parte : parte.substring(0, igual);
            String valor = igual < 0 ? "" : parte.substring(igual + 1);
            datos.put(URLDecoder.decode(clave, StandardCharsets.UTF_8),
                    URLDecoder.decode(valor, StandardCharsets.UTF_8));
        }
        return datos;
    }

    // ------------------------------------------------------------------
    // JSON de solo lectura (auditoria)
    // ------------------------------------------------------------------

    private String estadoJson() {
        StringBuilder b = new StringBuilder("{");
        b.append("\"usuarios\":").append(usuarios.size()).append(',');
        b.append("\"peliculas\":").append(peliculas.size()).append(',');
        b.append("\"interacciones\":").append(interacciones.size()).append(',');
        b.append("\"preferencias\":").append(preferencias.size()).append(',');
        b.append("\"nodos\":").append(modelo.nodos).append(',');
        b.append("\"hojas\":").append(modelo.hojas).append(',');
        b.append("\"profundidad\":").append(modelo.profundidad).append(',');
        b.append("\"aciertos\":").append(modelo.aciertos).append(',');
        b.append("\"total\":").append(modelo.total).append(',');
        b.append("\"accuracy\":").append(String.format(Locale.ROOT, "%.4f", modelo.accuracy)).append(',');
        b.append("\"precision\":").append(String.format(Locale.ROOT, "%.4f", modelo.precision)).append(',');
        b.append("\"recall\":").append(String.format(Locale.ROOT, "%.4f", modelo.recall)).append(',');
        b.append("\"f1\":").append(String.format(Locale.ROOT, "%.4f", modelo.f1)).append(',');
        b.append("\"arbol\":").append(j(modelo.arbol));
        return b.append('}').toString();
    }

    private String usuariosJson() {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < usuarios.size(); i++) {
            Usuario u = usuarios.get(i);
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(u.getId())
                    .append(",\"edad\":").append(u.getEdad())
                    .append(",\"pais\":").append(j(u.getPais())).append('}');
        }
        return b.append(']').toString();
    }

    private String peliculasJson() {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < peliculas.size(); i++) {
            Pelicula p = peliculas.get(i);
            if (i > 0) b.append(',');
            b.append(peliculaObjeto(p));
        }
        return b.append(']').toString();
    }

    private String peliculaObjeto(Pelicula p) {
        StringBuilder b = new StringBuilder("{");
        b.append("\"id\":").append(p.getId())
                .append(",\"titulo\":").append(j(p.getTitulo()))
                .append(",\"genero\":").append(j(p.getGenero().name()))
                .append(",\"duracion_min\":").append(p.getDuracionMin())
                .append(",\"clasificacion\":").append(j(p.getClasificacion().name()))
                .append(",\"anio\":").append(p.getAnio())
                .append(",\"pais_origen\":").append(j(p.getPaisOrigen()))
                .append(",\"casa_productora\":").append(j(p.getCasaProductora()))
                .append(",\"idioma_original\":").append(j(p.getIdiomaOriginal()))
                .append(",\"actores\":").append(j(String.join("|", p.getActores())));
        return b.append('}').toString();
    }

    private String interaccionesJson() {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < interacciones.size(); i++) {
            Interaccion x = interacciones.get(i);
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(x.getId())
                    .append(",\"id_usuario\":").append(x.getIdUsuario())
                    .append(",\"id_pelicula\":").append(x.getIdPelicula())
                    .append(",\"calificacion\":").append(x.getCalificacion())
                    .append(",\"fecha\":").append(j(x.getFecha().toString()))
                    .append(",\"visto\":").append(x.isVisto())
                    .append(",\"minutos_vistos\":").append(x.getMinutosVistos())
                    .append(",\"guardado_favoritos\":").append(x.isGuardadoFavoritos())
                    .append(",\"veces_vista\":").append(x.getVecesVista())
                    .append('}');
        }
        return b.append(']').toString();
    }

    private String preferenciasJson() {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < preferencias.size(); i++) {
            Preferencias p = preferencias.get(i);
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(p.getIdUsuario())
                    .append(",\"genero_favorito\":").append(j(nombreGenero(p.getGeneroFavorito())))
                    .append(",\"genero_secundario\":").append(j(nombreGenero(p.getGeneroSecundario())))
                    .append(",\"idioma_favorito\":").append(j(p.getIdiomaFavorito()))
                    .append(",\"actor_favorito\":").append(j(p.getActorFavorito()))
                    .append(",\"fecha_calculo\":").append(j(p.getFechaCalculo()))
                    .append('}');
        }
        return b.append(']').toString();
    }

    private String sugerenciasJson(Map<String, String> p) {
        int idUsuario = entero(p, "id_usuario");
        int limite = p.containsKey("limite") ? entero(p, "limite") : 3;
        Usuario usuario = obtenerUsuario(idUsuario);
        List<Pelicula> sugeridas = new Recomendador(repositorio).recomendar(usuario, limite);
        StringBuilder b = new StringBuilder("{\"id_usuario\":").append(idUsuario)
                .append(",\"peliculas\":[");
        for (int i = 0; i < sugeridas.size(); i++) {
            if (i > 0) b.append(',');
            b.append(j(sugeridas.get(i).getTitulo()));
        }
        return b.append("]}").toString();
    }

    private String recomendarJson(Map<String, String> p) {
        int idUsuario = entero(p, "id_usuario");
        int idPelicula = entero(p, "id_pelicula");
        Usuario usuario = obtenerUsuario(idUsuario);
        Pelicula pelicula = obtenerPelicula(idPelicula);
        ArbolDecision arbol = new ArbolDecision(repositorio);
        boolean recomendar = arbol.recomendar(usuario, pelicula);
        List<String> pasos = arbol.explicar(usuario, pelicula);

        StringBuilder b = new StringBuilder("{");
        b.append("\"usuario\":").append(j(usuario.getPais())).append(',');
        b.append("\"pelicula\":").append(j(pelicula.getTitulo())).append(',');
        b.append("\"recomendar\":").append(recomendar).append(',');
        b.append("\"pasos\":").append(arreglo(pasos));
        return b.append('}').toString();
    }

    private String j48Json(Map<String, String> p) throws Exception {
        if (modelo.j48 == null) {
            throw new IllegalArgumentException("No hay filas suficientes para entrenar J48");
        }
        Map<String, String> caso = new LinkedHashMap<>();
        caso.put("edad", texto(p, "edad"));
        caso.put("genero_pelicula", Genero.desdeTexto(texto(p, "genero_pelicula")).name());
        caso.put("duracion", texto(p, "duracion"));
        caso.put("coincide_genero", booleano(p, "coincide_genero") ? "SI" : "NO");
        caso.put("actor_favorito_presente",
                booleano(p, "actor_favorito_presente") ? "SI" : "NO");

        Instance instancia = PracticaJ48.crearCasoNuevo(modelo.tren, caso);
        double[] distribucion = modelo.j48.distributionForInstance(instancia);
        String etiqueta = modelo.tren.classAttribute()
                .value((int) modelo.j48.classifyInstance(instancia));

        StringBuilder b = new StringBuilder("{");
        b.append("\"prediccion\":").append(j(etiqueta)).append(',');
        b.append("\"no_recomendar\":").append(String.format(Locale.ROOT, "%.4f", distribucion[0])).append(',');
        b.append("\"recomendar\":").append(String.format(Locale.ROOT, "%.4f", distribucion[1]));
        return b.append('}').toString();
    }

    // ------------------------------------------------------------------
    // Aplicacion tipo Netflix
    // ------------------------------------------------------------------

    private String registrarJson(Map<String, String> p) throws Exception {
        String nombre = texto(p, "nombre");
        int edad = entero(p, "edad");
        String pais = texto(p, "pais");
        if (nombre.length() > 60) throw new IllegalArgumentException("Nombre demasiado largo");
        if (edad < 0 || edad > 120) throw new IllegalArgumentException("Edad fuera de rango");

        int id = siguienteId(usuarios);
        Map<String, String> datos = new LinkedHashMap<>(p);
        datos.put("id", String.valueOf(id));
        guardarUsuario(datos);
        nombres.put(id, nombre);
        guardarNombres();

        StringBuilder b = new StringBuilder("{");
        b.append("\"id\":").append(id).append(',')
                .append("\"nombre\":").append(j(nombre)).append(',')
                .append("\"edad\":").append(edad).append(',')
                .append("\"pais\":").append(j(pais));
        return b.append('}').toString();
    }

    private String perfilJson(Map<String, String> p) {
        Usuario u = obtenerUsuario(entero(p, "id_usuario"));
        Preferencias pref = preferenciaDe(u.getId());
        StringBuilder b = new StringBuilder("{");
        b.append("\"id\":").append(u.getId()).append(',')
                .append("\"nombre\":").append(j(nombres.getOrDefault(u.getId(), "Usuario " + u.getId()))).append(',')
                .append("\"edad\":").append(u.getEdad()).append(',')
                .append("\"pais\":").append(j(u.getPais())).append(',')
                .append("\"vistas\":").append(interaccionesVistas(u.getId())).append(',')
                .append("\"genero_favorito\":").append(j(nombreGenero(pref.getGeneroFavorito()))).append(',')
                .append("\"genero_secundario\":").append(j(nombreGenero(pref.getGeneroSecundario())));
        return b.append('}').toString();
    }

    private String catalogoJson(Map<String, String> p) {
        int idUsuario = p.containsKey("id_usuario") ? entero(p, "id_usuario") : 0;
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < peliculas.size(); i++) {
            if (i > 0) b.append(',');
            Pelicula x = peliculas.get(i);
            StringBuilder obj = new StringBuilder(peliculaObjeto(x));
            obj.setLength(obj.length() - 1);
            obj.append(",\"vistas\":").append(totalVistas(x.getId()))
                    .append(",\"promedio\":").append(String.format(Locale.ROOT, "%.2f", promedio(x.getId())))
                    .append(",\"color\":").append(j(color(x.getId())))
                    .append(",\"favorito\":").append(esFavorito(idUsuario, x.getId()));
            b.append(obj.append('}'));
        }
        return b.append(']').toString();
    }

    private String peliculaJson(Map<String, String> p) {
        Pelicula pelicula = obtenerPelicula(entero(p, "id_pelicula"));
        int idUsuario = p.containsKey("id_usuario") ? entero(p, "id_usuario") : 0;
        StringBuilder b = new StringBuilder(peliculaObjeto(pelicula));
        b.setLength(b.length() - 1);
        b.append(",\"vistas\":").append(totalVistas(pelicula.getId())).append(',')
                .append("\"promedio\":").append(String.format(Locale.ROOT, "%.2f",
                        promedio(pelicula.getId())))
                .append(",\"favorito\":").append(esFavorito(idUsuario, pelicula.getId()));
        return b.append('}').toString();
    }

    private String popularesJson(Map<String, String> p) {
        Usuario usuario = obtenerUsuario(entero(p, "id_usuario"));
        int limite = p.containsKey("limite") ? Math.max(1, entero(p, "limite")) : 12;
        final boolean imagenes = booleano(p, "imagenes");

        List<Pelicula> aptas = new ArrayList<>();
        for (Pelicula pelicula : peliculas) {
            if (pelicula.esAptaPara(usuario.getEdad())) aptas.add(pelicula);
        }
        aptas.sort(Comparator
                .comparingInt((Pelicula x) -> totalVistas(x.getId())).reversed()
                .thenComparing(Comparator.comparingDouble((Pelicula x) -> promedio(x.getId())).reversed())
                .thenComparingInt(Pelicula::getId));

        StringBuilder b = new StringBuilder("{\"para_edad\":").append(usuario.getEdad())
                .append(",\"peliculas\":[");
        for (int i = 0; i < Math.min(limite, aptas.size()); i++) {
            if (i > 0) b.append(',');
            Pelicula x = aptas.get(i);
            b.append("{\"id\":").append(x.getId())
                    .append(",\"titulo\":").append(j(x.getTitulo()))
                    .append(",\"genero\":").append(j(x.getGenero().name()))
                    .append(",\"clasificacion\":").append(j(x.getClasificacion().name()))
                    .append(",\"anio\":").append(x.getAnio())
                    .append(",\"duracion_min\":").append(x.getDuracionMin())
                    .append(",\"vistas\":").append(totalVistas(x.getId()))
                    .append(",\"promedio\":").append(String.format(Locale.ROOT, "%.2f", promedio(x.getId())));
            if (imagenes) b.append(",\"color\":").append(j(color(x.getId())));
            b.append(",\"favorito\":").append(esFavorito(usuario.getId(), x.getId()));
            b.append('}');
        }
        return b.append("]}").toString();
    }

    private String recomendadasJson(Map<String, String> p) {
        Usuario usuario = obtenerUsuario(entero(p, "id_usuario"));
        int limite = p.containsKey("limite") ? Math.max(1, entero(p, "limite")) : 8;

        Set<Integer> vistas = new TreeSet<>();
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == usuario.getId() && x.isVisto()) {
                vistas.add(x.getIdPelicula());
            }
        }
        List<Pelicula> candidatas = new ArrayList<>();
        for (Pelicula pelicula : peliculas) {
            if (pelicula.esAptaPara(usuario.getEdad()) && !vistas.contains(pelicula.getId())) {
                candidatas.add(pelicula);
            }
        }

        List<Pelicula> sugeridas = new ArrayList<>(
                new Recomendador(repositorio).recomendar(usuario, candidatas.size() + vistas.size()));
        List<Pelicula> ordenadas = new ArrayList<>();
        for (Pelicula sugerida : sugeridas) {
            if (!vistas.contains(sugerida.getId()) && sugerida.esAptaPara(usuario.getEdad())) {
                ordenadas.add(sugerida);
            }
        }
        for (Pelicula candidata : candidatas) {
            if (!ordenadas.contains(candidata)) ordenadas.add(candidata);
        }

        StringBuilder b = new StringBuilder("{\"id_usuario\":").append(usuario.getId())
                .append(",\"total\":").append(ordenadas.size())
                .append(",\"peliculas\":[");
        for (int i = 0; i < Math.min(limite, ordenadas.size()); i++) {
            if (i > 0) b.append(',');
            Pelicula x = ordenadas.get(i);
            b.append("{\"id\":").append(x.getId())
                    .append(",\"titulo\":").append(j(x.getTitulo()))
                    .append(",\"genero\":").append(j(x.getGenero().name()))
                    .append(",\"clasificacion\":").append(j(x.getClasificacion().name()))
                    .append(",\"anio\":").append(x.getAnio())
                    .append(",\"duracion_min\":").append(x.getDuracionMin())
                    .append(",\"vistas\":").append(totalVistas(x.getId()))
                    .append(",\"promedio\":").append(String.format(Locale.ROOT, "%.2f", promedio(x.getId())))
                    .append(",\"color\":").append(j(color(x.getId())))
                    .append(",\"favorito\":").append(esFavorito(usuario.getId(), x.getId()))
                    .append('}');
        }
        return b.append("]}").toString();
    }

    private String verJson(Map<String, String> p) throws Exception {
        int idUsuario = entero(p, "id_usuario");
        int idPelicula = entero(p, "id_pelicula");
        int nota = entero(p, "nota");
        Usuario usuario = obtenerUsuario(idUsuario);
        Pelicula pelicula = obtenerPelicula(idPelicula);
        if (nota < 1 || nota > 5) throw new IllegalArgumentException("La nota debe ser de 1 a 5");
        if (!pelicula.esAptaPara(usuario.getEdad())) {
            throw new IllegalArgumentException("Pelicula no apta para la edad del perfil");
        }

        Interaccion actual = null;
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == idUsuario && x.getIdPelicula() == idPelicula) {
                actual = x;
                break;
            }
        }

        final Interaccion guardada;
        if (actual == null) {
            guardada = new Interaccion(siguienteId(interacciones), idUsuario, idPelicula,
                    nota, LocalDate.now(), true, pelicula.getDuracionMin(), false, 1);
            interacciones.add(guardada);
        } else {
            guardada = new Interaccion(actual.getId(), idUsuario, idPelicula,
                    nota, LocalDate.now(), true, pelicula.getDuracionMin(),
                    actual.isGuardadoFavoritos(), Math.max(1, actual.getVecesVista() + 1));
            int indice = indiceDe(interacciones, actual.getId());
            interacciones.set(indice, guardada);
        }
        guardarCambios();

        StringBuilder b = new StringBuilder("{\"ok\":true")
                .append(",\"id_interaccion\":").append(guardada.getId())
                .append(",\"titulo\":").append(j(pelicula.getTitulo()))
                .append(",\"nota\":").append(nota)
                .append(",\"vistas_totales\":").append(totalVistas(idPelicula))
                .append(",\"promedio\":").append(String.format(Locale.ROOT, "%.2f", promedio(idPelicula)));
        return b.append('}').toString();
    }

    private String historialJson(Map<String, String> p) {
        Usuario usuario = obtenerUsuario(entero(p, "id_usuario"));
        List<Interaccion> historial = new ArrayList<>();
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == usuario.getId() && x.isVisto()) historial.add(x);
        }
        historial.sort(Comparator.comparing(Interaccion::getFecha).reversed()
                .thenComparing(Comparator.comparingInt(Interaccion::getId).reversed()));

        StringBuilder b = new StringBuilder("{\"id_usuario\":").append(usuario.getId())
                .append(",\"total\":").append(historial.size())
                .append(",\"peliculas\":[");
        for (int i = 0; i < historial.size(); i++) {
            if (i > 0) b.append(',');
            Interaccion x = historial.get(i);
            Pelicula pelicula = obtenerPelicula(x.getIdPelicula());
            b.append("{\"id\":").append(pelicula.getId())
                    .append(",\"titulo\":").append(j(pelicula.getTitulo()))
                    .append(",\"genero\":").append(j(pelicula.getGenero().name()))
                    .append(",\"clasificacion\":").append(j(pelicula.getClasificacion().name()))
                    .append(",\"anio\":").append(pelicula.getAnio())
                    .append(",\"nota\":").append(x.getCalificacion())
                    .append(",\"fecha\":").append(j(x.getFecha().toString()))
                    .append(",\"minutos_vistos\":").append(x.getMinutosVistos())
                    .append(",\"veces_vista\":").append(x.getVecesVista())
                    .append(",\"color\":").append(j(color(pelicula.getId())))
                    .append('}');
        }
        return b.append("]}").toString();
    }

    private String favoritosJson(Map<String, String> p) {
        Usuario usuario = obtenerUsuario(entero(p, "id_usuario"));
        List<Interaccion> favoritos = new ArrayList<>();
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == usuario.getId() && x.isGuardadoFavoritos()
                    && obtenerPelicula(x.getIdPelicula()).esAptaPara(usuario.getEdad())) {
                favoritos.add(x);
            }
        }
        favoritos.sort(Comparator.comparing(Interaccion::getFecha).reversed()
                .thenComparing(Comparator.comparingInt(Interaccion::getId).reversed()));

        StringBuilder b = new StringBuilder("{\"id_usuario\":").append(usuario.getId())
                .append(",\"total\":").append(favoritos.size())
                .append(",\"peliculas\":[");
        for (int i = 0; i < favoritos.size(); i++) {
            Interaccion x = favoritos.get(i);
            Pelicula pelicula = obtenerPelicula(x.getIdPelicula());
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(pelicula.getId())
                    .append(",\"titulo\":").append(j(pelicula.getTitulo()))
                    .append(",\"genero\":").append(j(pelicula.getGenero().name()))
                    .append(",\"clasificacion\":").append(j(pelicula.getClasificacion().name()))
                    .append(",\"anio\":").append(pelicula.getAnio())
                    .append(",\"duracion_min\":").append(pelicula.getDuracionMin())
                    .append(",\"vistas\":").append(totalVistas(pelicula.getId()))
                    .append(",\"promedio\":").append(String.format(Locale.ROOT, "%.2f", promedio(pelicula.getId())))
                    .append(",\"nota\":").append(x.getCalificacion())
                    .append(",\"visto\":").append(x.isVisto())
                    .append(",\"fecha\":").append(j(x.getFecha().toString()))
                    .append(",\"color\":").append(j(color(pelicula.getId())))
                    .append(",\"favorito\":true");
            b.append('}');
        }
        return b.append("]}").toString();
    }

    private String favoritoJson(Map<String, String> p) throws Exception {
        int idUsuario = entero(p, "id_usuario");
        int idPelicula = entero(p, "id_pelicula");
        boolean guardar = booleano(p, "guardar");
        Usuario usuario = obtenerUsuario(idUsuario);
        Pelicula pelicula = obtenerPelicula(idPelicula);
        if (!pelicula.esAptaPara(usuario.getEdad())) {
            throw new IllegalArgumentException("Pelicula no apta para la edad del perfil");
        }

        Interaccion actual = null;
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == idUsuario && x.getIdPelicula() == idPelicula) {
                actual = x;
                break;
            }
        }

        boolean cambio = false;
        if (actual == null && guardar) {
            interacciones.add(new Interaccion(siguienteId(interacciones), idUsuario, idPelicula,
                    0, LocalDate.now(), false, 0, true, 0));
            cambio = true;
        } else if (actual != null && actual.isGuardadoFavoritos() != guardar) {
            Interaccion reemplazo = new Interaccion(actual.getId(), idUsuario, idPelicula,
                    actual.getCalificacion(), actual.getFecha(), actual.isVisto(),
                    actual.getMinutosVistos(), guardar, actual.getVecesVista());
            interacciones.set(indiceDe(interacciones, actual.getId()), reemplazo);
            cambio = true;
        }
        if (cambio) guardarCambios();

        StringBuilder b = new StringBuilder("{\"ok\":true")
                .append(",\"guardado\":").append(guardar)
                .append(",\"titulo\":").append(j(pelicula.getTitulo()))
                .append(",\"total\":").append(contarFavoritos(idUsuario));
        return b.append('}').toString();
    }

    private boolean esFavorito(int idUsuario, int idPelicula) {
        if (idUsuario <= 0) return false;
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == idUsuario && x.getIdPelicula() == idPelicula) {
                return x.isGuardadoFavoritos();
            }
        }
        return false;
    }

    private int contarFavoritos(int idUsuario) {
        int total = 0;
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == idUsuario && x.isGuardadoFavoritos()) total++;
        }
        return total;
    }

    private int totalVistas(int idPelicula) {
        int total = 0;
        for (Interaccion x : interacciones) {
            if (x.getIdPelicula() == idPelicula && x.isVisto()) {
                total += Math.max(1, x.getVecesVista());
            }
        }
        return total;
    }

    private double promedio(int idPelicula) {
        double suma = 0;
        int cantidad = 0;
        for (Interaccion x : interacciones) {
            if (x.getIdPelicula() == idPelicula && x.getCalificacion() > 0) {
                suma += x.getCalificacion();
                cantidad++;
            }
        }
        return cantidad == 0 ? 0.0 : suma / cantidad;
    }

    private int interaccionesVistas(int idUsuario) {
        int total = 0;
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == idUsuario && x.isVisto()) total++;
        }
        return total;
    }

    private Preferencias preferenciaDe(int idUsuario) {
        for (Preferencias p : preferencias) {
            if (p.getIdUsuario() == idUsuario) return p;
        }
        return new Preferencias(idUsuario);
    }

    private static String color(int id) {
        String[] colores = {"#e50914", "#2e7d32", "#1565c0", "#6a1b9a", "#ef6c00", "#00838f"};
        return colores[Math.abs(id) % colores.length];
    }

    // ------------------------------------------------------------------
    // CRUD y persistencia
    // ------------------------------------------------------------------

    private void guardarUsuario(Map<String, String> p) throws Exception {
        int id = entero(p, "id");
        int edad = entero(p, "edad");
        String pais = texto(p, "pais");
        if (edad < 0 || edad > 120) throw new IllegalArgumentException("Edad fuera de rango");
        if (id == 0) id = siguienteId(usuarios);
        Usuario nuevo = new Usuario(id, edad, pais);
        int indice = indiceDe(usuarios, id);
        if (indice < 0) usuarios.add(nuevo); else usuarios.set(indice, nuevo);
        guardarCambios();
    }

    private void eliminarUsuario(int id) throws Exception {
        for (Interaccion x : interacciones) {
            if (x.getIdUsuario() == id) {
                throw new IllegalArgumentException("El usuario tiene interacciones; borrelas primero");
            }
        }
        int indice = indiceDe(usuarios, id);
        if (indice < 0) throw new IllegalArgumentException("Usuario no encontrado");
        usuarios.remove(indice);
        nombres.remove(id);
        guardarNombres();
        guardarCambios();
    }

    private void guardarPelicula(Map<String, String> p) throws Exception {
        int id = entero(p, "id");
        String titulo = texto(p, "titulo");
        Genero genero = Genero.desdeTexto(texto(p, "genero"));
        int duracion = entero(p, "duracion_min");
        Clasificacion clasificacion = Clasificacion.desdeTexto(texto(p, "clasificacion"));
        int anio = entero(p, "anio");
        String paisOrigen = texto(p, "pais_origen");
        String casa = texto(p, "casa_productora");
        String idioma = texto(p, "idioma_original");
        List<String> actores = actores(p);

        if (id == 0) id = siguienteId(peliculas);
        Pelicula nueva = new Pelicula(id, titulo, genero, duracion, clasificacion,
                anio, paisOrigen, casa, idioma, actores);
        int indice = indiceDe(peliculas, id);
        if (indice < 0) peliculas.add(nueva); else peliculas.set(indice, nueva);
        guardarCambios();
    }

    private void eliminarPelicula(int id) throws Exception {
        for (Interaccion x : interacciones) {
            if (x.getIdPelicula() == id) {
                throw new IllegalArgumentException("La pelicula tiene interacciones; borrelas primero");
            }
        }
        int indice = indiceDe(peliculas, id);
        if (indice < 0) throw new IllegalArgumentException("Pelicula no encontrada");
        peliculas.remove(indice);
        guardarCambios();
    }

    private void guardarInteraccion(Map<String, String> p) throws Exception {
        int id = entero(p, "id");
        int idUsuario = entero(p, "id_usuario");
        int idPelicula = entero(p, "id_pelicula");
        int calificacion = entero(p, "calificacion");
        LocalDate fecha = LocalDate.parse(texto(p, "fecha"));
        boolean visto = booleano(p, "visto");
        int minutos = entero(p, "minutos_vistos");
        boolean favorito = booleano(p, "guardado_favoritos");
        int veces = entero(p, "veces_vista");

        obtenerUsuario(idUsuario);
        obtenerPelicula(idPelicula);
        if (id == 0) id = siguienteId(interacciones);
        Interaccion nueva = new Interaccion(id, idUsuario, idPelicula, calificacion,
                fecha, visto, minutos, favorito, veces);
        int indice = indiceDe(interacciones, id);
        if (indice < 0) interacciones.add(nueva); else interacciones.set(indice, nueva);
        guardarCambios();
    }

    private void eliminarInteraccion(int id) throws Exception {
        int indice = indiceDe(interacciones, id);
        if (indice < 0) throw new IllegalArgumentException("Interaccion no encontrada");
        interacciones.remove(indice);
        guardarCambios();
    }

    private void restablecer() throws Exception {
        String[] nombres = {"usuarios.csv", "peliculas.csv", "interacciones.csv",
                "preferencias.csv", "perfiles_web.csv"};
        for (String nombre : nombres) Files.deleteIfExists(carpeta.resolve(nombre));
        recargar();
    }

    private void guardarCambios() throws Exception {
        StringBuilder usuariosCsv = new StringBuilder("id_usuario;edad;pais\n");
        for (Usuario u : usuarios) {
            usuariosCsv.append(u.getId()).append(';').append(u.getEdad())
                    .append(';').append(u.getPais()).append('\n');
        }

        StringBuilder peliculasCsv = new StringBuilder(
                "id_pelicula;titulo;genero;duracion_min;clasificacion;anio;pais_origen;"
                + "casa_productora;idioma_original;actores\n");
        for (Pelicula p : peliculas) {
            peliculasCsv.append(p.getId()).append(';').append(p.getTitulo()).append(';')
                    .append(p.getGenero().name()).append(';').append(p.getDuracionMin()).append(';')
                    .append(p.getClasificacion().name()).append(';').append(p.getAnio()).append(';')
                    .append(p.getPaisOrigen()).append(';').append(p.getCasaProductora()).append(';')
                    .append(p.getIdiomaOriginal()).append(';')
                    .append(String.join("|", p.getActores())).append('\n');
        }

        StringBuilder interaccionesCsv = new StringBuilder(
                "id_interaccion;id_usuario;id_pelicula;calificacion;fecha;visto;"
                + "minutos_vistos;guardado_favoritos;veces_vista\n");
        for (Interaccion x : interacciones) {
            interaccionesCsv.append(x.getId()).append(';').append(x.getIdUsuario()).append(';')
                    .append(x.getIdPelicula()).append(';')
                    .append(x.getCalificacion() == 0 ? "" : String.valueOf(x.getCalificacion()))
                    .append(';').append(x.getFecha()).append(';')
                    .append(x.isVisto() ? "SI" : "NO").append(';')
                    .append(x.getMinutosVistos()).append(';')
                    .append(x.isGuardadoFavoritos() ? "SI" : "NO").append(';')
                    .append(x.getVecesVista()).append('\n');
        }

        StringBuilder preferenciasCsv = new StringBuilder(
                "id_usuario;genero_favorito;genero_secundario;idioma_favorito;"
                + "actor_favorito;fecha_calculo\n");
        for (Preferencias p : preferenciasParaEscritura()) {
            preferenciasCsv.append(p.getIdUsuario()).append(';')
                    .append(nombreGenero(p.getGeneroFavorito())).append(';')
                    .append(nombreGenero(p.getGeneroSecundario())).append(';')
                    .append(p.getIdiomaFavorito()).append(';')
                    .append(p.getActorFavorito()).append(';')
                    .append(p.getFechaCalculo()).append('\n');
        }

        Files.createDirectories(carpeta);
        Files.write(carpeta.resolve("usuarios.csv"),
                usuariosCsv.toString().getBytes(StandardCharsets.UTF_8));
        Files.write(carpeta.resolve("peliculas.csv"),
                peliculasCsv.toString().getBytes(StandardCharsets.UTF_8));
        Files.write(carpeta.resolve("interacciones.csv"),
                interaccionesCsv.toString().getBytes(StandardCharsets.UTF_8));
        Files.write(carpeta.resolve("preferencias.csv"),
                preferenciasCsv.toString().getBytes(StandardCharsets.UTF_8));
        recargar();
    }

    private List<Preferencias> preferenciasParaEscritura() {
        Map<Integer, String> fechas = new LinkedHashMap<>();
        for (Preferencias p : preferencias) {
            fechas.put(p.getIdUsuario(), p.getFechaCalculo());
        }
        Map<Integer, Pelicula> catalogo = new LinkedHashMap<>();
        for (Pelicula p : peliculas) catalogo.put(p.getId(), p);
        Map<Integer, List<Interaccion>> porUsuario = new LinkedHashMap<>();
        for (Interaccion x : interacciones) {
            porUsuario.computeIfAbsent(x.getIdUsuario(), clave -> new ArrayList<>()).add(x);
        }

        List<Preferencias> salida = new ArrayList<>();
        for (Usuario u : usuarios) {
            Preferencias p = new Preferencias(u.getId());
            String fecha = fechas.get(u.getId());
            if (fecha != null) p.setFechaCalculo(fecha);
            List<Interaccion> historial = porUsuario.getOrDefault(
                    u.getId(), Collections.<Interaccion>emptyList());
            p.calcularDesde(historial, catalogo);
            salida.add(p);
        }
        return salida;
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private Usuario obtenerUsuario(int id) {
        for (Usuario u : usuarios) if (u.getId() == id) return u;
        throw new IllegalArgumentException("Usuario no encontrado: " + id);
    }

    private Pelicula obtenerPelicula(int id) {
        for (Pelicula p : peliculas) if (p.getId() == id) return p;
        throw new IllegalArgumentException("Pelicula no encontrada: " + id);
    }

    private static int indiceDe(List<? extends Object> lista, int id) {
        for (int i = 0; i < lista.size(); i++) {
            Object actual = lista.get(i);
            if (actual instanceof Usuario && ((Usuario) actual).getId() == id) return i;
            if (actual instanceof Pelicula && ((Pelicula) actual).getId() == id) return i;
            if (actual instanceof Interaccion && ((Interaccion) actual).getId() == id) return i;
        }
        return -1;
    }

    private static int siguienteId(List<? extends Object> lista) {
        int maximo = 0;
        for (Object actual : lista) {
            if (actual instanceof Usuario) maximo = Math.max(maximo, ((Usuario) actual).getId());
            if (actual instanceof Pelicula) maximo = Math.max(maximo, ((Pelicula) actual).getId());
            if (actual instanceof Interaccion) maximo = Math.max(maximo, ((Interaccion) actual).getId());
        }
        return maximo + 1;
    }

    private static String nombreGenero(Genero genero) {
        return genero == null ? Preferencias.SIN_DEFINIR : genero.name();
    }

    private static String texto(Map<String, String> p, String clave) {
        String valor = p.get(clave);
        if (valor == null) throw new IllegalArgumentException("Falta " + clave);
        valor = valor.trim();
        if (valor.isEmpty() || valor.contains(";")
                || valor.contains("\n") || valor.contains("\r")) {
            throw new IllegalArgumentException("Valor invalido en " + clave);
        }
        return valor;
    }

    private static List<String> actores(Map<String, String> p) {
        String campo = p.get("actores");
        if (campo == null) throw new IllegalArgumentException("Falta actores");
        if (campo.contains(";") || campo.contains("\n") || campo.contains("\r")) {
            throw new IllegalArgumentException("Valor invalido en actores");
        }
        List<String> salida = new ArrayList<>();
        for (String nombre : Arrays.asList(campo.split("\\|", -1))) {
            if (!nombre.trim().isEmpty()) salida.add(nombre.trim());
        }
        return salida;
    }

    private static int entero(Map<String, String> p, String clave) {
        try {
            return Integer.parseInt(texto(p, clave));
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(clave + " debe ser un entero");
        }
    }

    private static boolean booleano(Map<String, String> p, String clave) {
        String valor = texto(p, clave).toLowerCase(Locale.ROOT);
        return valor.equals("si") || valor.equals("s") || valor.equals("true")
                || valor.equals("1") || valor.equals("on");
    }

    private static String arreglo(List<String> valores) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < valores.size(); i++) {
            if (i > 0) b.append(',');
            b.append(j(valores.get(i)));
        }
        return b.append(']').toString();
    }

    private static String j(String valor) {
        if (valor == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < valor.length(); i++) {
            char c = valor.charAt(i);
            if (c == '\\') b.append("\\\\");
            else if (c == '"') b.append("\\\"");
            else if (c == '\n') b.append("\\n");
            else if (c == '\r') b.append("\\r");
            else if (c == '\t') b.append("\\t");
            else if (c < 0x20) b.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private static String ok() {
        return "{\"ok\":true}";
    }
}
