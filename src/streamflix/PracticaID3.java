package streamflix;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Guia practica de ID3 aplicada a StreamFlix.
 *
 * Son los 5 pasos de la guia, pero ahora con el dataset REAL del proyecto:
 * los 1000 registros de interacciones.csv, cruzados con usuarios.csv,
 * peliculas.csv y preferencias.csv a traves de RepositorioStreamFlix.
 *
 *   PASO 1  Entropia inicial de la variable objetivo.
 *   PASO 2  Ganancia de informacion de cada predictor.
 *   PASO 3  Mejor atributo (raiz) y construccion recursiva del arbol.
 *   PASO 4  Prediccion de un caso nuevo recorriendo el arbol.
 *   PASO 5  Impresion de entropias, ganancias, arbol y prediccion.
 *
 * La etiqueta sale de Interaccion.esPositiva() (visto y calificacion 4 o 5),
 * no del arbol que luego se entrena: asi no hay circularidad. Se excluyen
 * "guardado_favoritos" y "minutos_vistos" porque solo se conocen despues
 * de recomendar.
 *
 * Los dos predictores que viven en Preferencias (coincide_genero y
 * actor_favorito_presente) se calculan por fila con "leave one out": se
 * usan las demas interacciones del mismo usuario, SIN la fila actual.
 * Asi la respuesta de esa fila no puede filtrarse en su propio predictor.
 */
public class PracticaID3 {

    static final String RECOMENDAR = "Recomendar";
    static final String NO_RECOMENDAR = "No recomendar";

    /** Columnas de la tabla de entrenamiento derivada de los 4 CSV. */
    static final String[] CABECERA = {
        "id_interaccion", "usuario", "edad", "genero_pelicula", "duracion",
        "minutos_vistos", "coincide_genero", "actor_favorito_presente",
        "guardado_favoritos", "calificacion", "resultado"
    };

    /**
     * Predictores permitidos, todos conocidos ANTES de recomendar.
     * NO entran:
     *  - guardado_favoritos: es una accion posterior a la recomendacion.
     *  - minutos_vistos: solo se conoce despues de que el usuario vio la
     *    pelicula; es una consecuencia, no una causa de la recomendacion.
     *  - calificacion: es la que define la etiqueta, asi que tambien seria
     *    una fuga si se usara para predecir.
     */
    static final String[] PREDICTORES = {
        "edad", "genero_pelicula", "duracion",
        "coincide_genero", "actor_favorito_presente"
    };

    /** Se deriva de la cabecera para que no se desincronice si cambia el tablero. */
    static final int COL_OBJETIVO = CABECERA.length - 1;  // columna "resultado"

    /** Division determinista: id 1..800 entrenamiento, 801..1000 prueba. */
    static final int TAMANO_ENTRENAMIENTO = 800;

    private static final int EDAD_NINO = 13;
    private static final int EDAD_ADOLESCENTE = 17;
    private static final int DURACION_CORTA = 100;
    private static final int DURACION_MEDIA = 120;

    private static final double LOG_2 = Math.log(2.0);
    private static final double EPSILON = 1e-9;

    /** Estructura de cada nodo del arbol. */
    static class Nodo {
        String atributo;                 // pregunta, por ejemplo "Edad?"
        String prediccion;               // respuesta final si es hoja
        String mayoria;                  // clase mayoritaria del grupo que llega aqui
        Map<String, Nodo> ramas = new LinkedHashMap<>();
    }

    /** Las dos particiones usadas para medir rendimiento con datos no vistos. */
    static class Division {
        final List<String[]> entrenamiento;
        final List<String[]> prueba;

        Division(List<String[]> entrenamiento, List<String[]> prueba) {
            this.entrenamiento = entrenamiento;
            this.prueba = prueba;
        }
    }

    // ------------------------------------------------------------------
    // PASO 1: entropia
    // ------------------------------------------------------------------

    /** Entropia de Shannon H(S), con logaritmo en base 2. */
    public static double calcularEntropia(List<String[]> datos) {
        Objects.requireNonNull(datos, "La lista de datos no puede ser null");
        int total = datos.size();
        if (total == 0) return 0.0;

        long cantRecomendar = datos.stream()
                .filter(f -> esRecomendar(f[COL_OBJETIVO])).count();
        long cantNo = total - cantRecomendar;

        double pSi = (double) cantRecomendar / total;
        double pNo = (double) cantNo / total;

        double entropia = 0.0;
        if (pSi > 0) entropia -= pSi * (Math.log(pSi) / LOG_2);
        if (pNo > 0) entropia -= pNo * (Math.log(pNo) / LOG_2);
        return entropia;
    }

    // ------------------------------------------------------------------
    // PASO 2: ganancias
    // ------------------------------------------------------------------

    /** Ganancia de informacion: G(S,A) = H(S) - H(S|A). */
    public static double ganancia(List<String[]> datos, String atributo) {
        Objects.requireNonNull(datos, "La lista de datos no puede ser null");
        if (datos.isEmpty()) {
            throw new IllegalArgumentException("No hay datos para calcular la ganancia");
        }
        int col = columnaDe(atributo);      // valida que el predictor exista

        Set<String> valores = new TreeSet<>();
        for (String[] fila : datos) {
            valores.add(fila[col]);
        }

        double entropiaDespues = 0.0;
        for (String valor : valores) {
            List<String[]> subgrupo = filtrarDatos(datos, col, valor);
            double peso = (double) subgrupo.size() / datos.size();
            entropiaDespues += peso * calcularEntropia(subgrupo);
        }
        return calcularEntropia(datos) - entropiaDespues;
    }

    /** Entropia condicionada H(S|A), util para la tabla del informe. */
    public static double entropiaCondicionada(List<String[]> datos, String atributo) {
        return calcularEntropia(datos) - ganancia(datos, atributo);
    }

    /** Elige el predictor con mayor ganancia (si empatan, el primero de la lista). */
    public static String elegirMejorAtributo(List<String[]> datos, List<String> atributos) {
        Objects.requireNonNull(datos, "La lista de datos no puede ser null");
        Objects.requireNonNull(atributos, "La lista de atributos no puede ser null");
        if (datos.isEmpty() || atributos.isEmpty()) {
            throw new IllegalArgumentException("Se necesitan datos y al menos un predictor");
        }

        double mejorGanancia = -1.0;
        String mejorAtributo = atributos.get(0);
        for (String atributo : atributos) {
            double g = ganancia(datos, atributo);
            if (g > mejorGanancia) {
                mejorGanancia = g;
                mejorAtributo = atributo;
            }
        }
        return mejorAtributo;
    }

    // ------------------------------------------------------------------
    // PASO 3: arbol recursivo
    // ------------------------------------------------------------------

    public static Nodo construirArbolID3(List<String[]> datos, List<String> atributos) {
        Objects.requireNonNull(datos, "La lista de datos no puede ser null");
        Objects.requireNonNull(atributos, "La lista de atributos no puede ser null");
        if (datos.isEmpty()) {
            throw new IllegalArgumentException("No hay datos para construir el arbol");
        }
        return construir(datos, atributos, obtenerClaseMayoritaria(datos));
    }

    /**
     * La mayoria del padre se hereda a los subgrupos vacios o sin atributos.
     * Asi el valor por defecto siempre sale calculado de los datos.
     * Ademas se corta si la mejor ganancia es cero: preguntar un atributo
     * que no separa nada solo anadiria nodos inutiles.
     */
    private static Nodo construir(List<String[]> datos, List<String> atributos,
                                  String mayoriaPadre) {
        Nodo nodo = new Nodo();
        nodo.mayoria = mayoriaPadre;

        // Condicion de parada: grupo vacio, grupo puro o sin atributos.
        if (datos.isEmpty() || calcularEntropia(datos) <= EPSILON || atributos.isEmpty()) {
            nodo.prediccion = datos.isEmpty() ? mayoriaPadre : obtenerClaseMayoritaria(datos);
            return nodo;
        }

        String mejorAttr = elegirMejorAtributo(datos, atributos);
        if (ganancia(datos, mejorAttr) <= EPSILON) {
            nodo.prediccion = obtenerClaseMayoritaria(datos);
            return nodo;
        }
        nodo.atributo = mejorAttr;
        int col = columnaDe(mejorAttr);

        Set<String> valores = new TreeSet<>();
        for (String[] fila : datos) {
            valores.add(fila[col]);
        }

        for (String valor : valores) {
            List<String[]> subgrupo = filtrarDatos(datos, col, valor);
            String mayoriaHijo = subgrupo.isEmpty()
                    ? mayoriaPadre : obtenerClaseMayoritaria(subgrupo);
            List<String> restantes = new ArrayList<>(atributos);
            restantes.remove(mejorAttr);
            nodo.ramas.put(valor, construir(subgrupo, restantes, mayoriaHijo));
        }
        return nodo;
    }

    // ------------------------------------------------------------------
    // PASO 4: prediccion
    // ------------------------------------------------------------------

    /** Recorre el arbol usando los valores del caso nuevo. */
    public static String predecir(Nodo nodo, Map<String, String> caso) {
        Objects.requireNonNull(nodo, "El arbol no puede ser null");
        Objects.requireNonNull(caso, "El caso nuevo no puede ser null");

        while (nodo.prediccion == null) {
            columnaDe(nodo.atributo);          // valida la pregunta del nodo
            String valor = caso.get(nodo.atributo);
            Nodo siguiente = nodo.ramas.get(valor);
            if (siguiente == null) {
                // Categoria no vista: clase mayoritaria calculada, no un literal fijo.
                return nodo.mayoria != null ? nodo.mayoria : NO_RECOMENDAR;
            }
            nodo = siguiente;
        }
        return nodo.prediccion;
    }

    // ------------------------------------------------------------------
    // Construccion del dataset desde los CSV
    // ------------------------------------------------------------------

    /** Usa la carpeta data/ por defecto, igual que Main y Prueba. */
    public static List<String[]> crearInteracciones() {
        return crearInteracciones(Paths.get("data"));
    }

    /**
     * Convierte los 1000 registros de interacciones.csv en la tabla de
     * entrenamiento. Cada fila se cruza con su usuario, su pelicula y su
     * perfil. El perfil se recalcula SIN la fila que se esta etiquetando.
     */
    public static List<String[]> crearInteracciones(Path carpetaDatos) {
        return crearInteracciones(carpetaDatos, null);
    }

    /**
     * Variante para la division entrenamiento/prueba. Con idsEntrenamiento
     * null se mantiene el comportamiento original (leave one out sobre las
     * 1000 filas). Con un conjunto de ids, el perfil de TODAS las filas se
     * calcula solo con interacciones de entrenamiento:
     *   - fila de entrenamiento: leave one out dentro de entrenamiento;
     *   - fila de prueba: todas las interacciones de entrenamiento del usuario.
     * Asi ninguna etiqueta de prueba puede filtrarse en su propio predictor.
     */
    public static List<String[]> crearInteracciones(Path carpetaDatos,
                                                     Set<Integer> idsEntrenamiento) {
        RepositorioStreamFlix repositorio = new RepositorioStreamFlix();
        try {
            repositorio.cargarTodo(carpetaDatos);
        } catch (IOException e) {
            throw new IllegalStateException(
                    "No se pudieron cargar los CSV desde " + carpetaDatos, e);
        }

        boolean division = idsEntrenamiento != null;
        Map<Integer, Pelicula> catalogo = new LinkedHashMap<>();
        for (Pelicula pelicula : repositorio.getPeliculas()) {
            catalogo.put(pelicula.getId(), pelicula);
        }
        Map<Integer, List<Interaccion>> historialPorUsuario = new LinkedHashMap<>();
        for (Interaccion interaccion : repositorio.getInteracciones()) {
            if (division && !idsEntrenamiento.contains(interaccion.getId())) continue;
            historialPorUsuario.computeIfAbsent(interaccion.getIdUsuario(),
                    clave -> new ArrayList<>()).add(interaccion);
        }

        List<String[]> filas = new ArrayList<>();
        for (Interaccion interaccion : repositorio.getInteracciones()) {
            int idUsuario = interaccion.getIdUsuario();
            Usuario usuario = repositorio.buscarUsuario(idUsuario)
                    .orElseThrow(() -> new IllegalStateException("FK rota: usuario " + idUsuario));
            Pelicula pelicula = catalogo.get(interaccion.getIdPelicula());
            if (pelicula == null) {
                throw new IllegalStateException(
                        "FK rota: pelicula " + interaccion.getIdPelicula());
            }

            boolean esEntrenamiento = !division
                    || idsEntrenamiento.contains(interaccion.getId());
            List<Interaccion> otros = new ArrayList<>(
                    historialPorUsuario.getOrDefault(idUsuario, new ArrayList<>()));
            if (esEntrenamiento) {
                otros.remove(interaccion);   // leave one out dentro de entrenamiento
            }
            Preferencias perfil = new Preferencias(idUsuario);
            perfil.calcularDesde(otros, catalogo);

            Genero generoFavorito = perfil.getGeneroFavorito();
            String actorFavorito = perfil.getActorFavorito();
            boolean coincideGenero = generoFavorito != null
                    && generoFavorito == pelicula.getGenero();
            boolean actorPresente = !Preferencias.SIN_DEFINIR.equals(actorFavorito)
                    && pelicula.contieneActor(actorFavorito);

            boolean recomendar = interaccion.esPositiva();
            filas.add(new String[] {
                String.valueOf(interaccion.getIdInteraccion()),
                String.valueOf(idUsuario),
                categoriaEdad(usuario.getEdad()),
                pelicula.getGenero().name(),
                categoriaDuracion(pelicula.getDuracionMin()),
                categoriaMinutos(interaccion.getMinutosVistos(), pelicula.getDuracionMin()),
                siNo(coincideGenero),
                siNo(actorPresente),
                siNo(interaccion.isGuardadoFavoritos()),
                String.valueOf(interaccion.getCalificacion()),
                recomendar ? RECOMENDAR : NO_RECOMENDAR
            });
        }
        return filas;
    }

    /** Division determinista por id_interaccion: 1..800 y 801..1000. */
    public static Division dividir(List<String[]> datos) {
        List<String[]> tren = new ArrayList<>();
        List<String[]> prueba = new ArrayList<>();
        for (String[] fila : datos) {
            int id = Integer.parseInt(fila[0]);
            if (id <= TAMANO_ENTRENAMIENTO) tren.add(fila); else prueba.add(fila);
        }
        return new Division(tren, prueba);
    }

    /** Nino menor de 13, Adolescente de 13 a 16, Adulto desde 17. */
    private static String categoriaEdad(int edad) {
        if (edad < EDAD_NINO) return "Nino";
        if (edad < EDAD_ADOLESCENTE) return "Adolescente";
        return "Adulto";
    }

    /** Corta por debajo de 100 min, Media de 100 a 119, Larga desde 120. */
    private static String categoriaDuracion(int minutos) {
        if (minutos < DURACION_CORTA) return "Corta";
        if (minutos < DURACION_MEDIA) return "Media";
        return "Larga";
    }

    /** Categoria informativa de la columna excluida minutos_vistos. */
    private static String categoriaMinutos(int vistos, int duracion) {
        if (vistos <= 0) return "Ninguno";
        if (vistos < duracion / 2) return "Poco";
        if (vistos < duracion) return "Parcial";
        return "Completo";
    }

    private static String siNo(boolean valor) {
        return valor ? "SI" : "NO";
    }

    // ------------------------------------------------------------------
    // Metodos auxiliares
    // ------------------------------------------------------------------

    private static List<String[]> filtrarDatos(List<String[]> datos, int col, String valor) {
        List<String[]> resultado = new ArrayList<>();
        for (String[] fila : datos) {
            if (fila[col].equals(valor)) resultado.add(fila);
        }
        return resultado;
    }

    private static String obtenerClaseMayoritaria(List<String[]> datos) {
        if (datos.isEmpty()) return NO_RECOMENDAR;
        long cantRecomendar = datos.stream()
                .filter(f -> esRecomendar(f[COL_OBJETIVO])).count();
        return cantRecomendar >= (datos.size() - cantRecomendar)
                ? RECOMENDAR : NO_RECOMENDAR;
    }

    /** Cuenta nodos (decision + hojas) del arbol. */
    public static int contarNodos(Nodo nodo) {
        if (nodo == null) return 0;
        int total = 1;
        for (Nodo hijo : nodo.ramas.values()) total += contarNodos(hijo);
        return total;
    }

    /** Cuenta solo las hojas del arbol. */
    public static int contarHojas(Nodo nodo) {
        if (nodo == null) return 0;
        if (nodo.prediccion != null) return 1;
        int total = 0;
        for (Nodo hijo : nodo.ramas.values()) total += contarHojas(hijo);
        return total;
    }

    /**
     * Poda posterior: cada subarbol cuyas hojas dan todas la misma clase
     * se sustituye por una sola hoja. Devuelve un arbol NUEVO, sin tocar el
     * original, para poder comparar los dos.
     */
    public static Nodo podar(Nodo nodo) {
        if (nodo.prediccion != null) {
            Nodo hoja = new Nodo();
            hoja.prediccion = nodo.prediccion;
            hoja.mayoria = nodo.mayoria;
            return hoja;
        }
        Map<String, Nodo> hijos = new LinkedHashMap<>();
        for (Map.Entry<String, Nodo> entrada : nodo.ramas.entrySet()) {
            hijos.put(entrada.getKey(), podar(entrada.getValue()));
        }
        String unica = null;
        boolean mismaClase = true;
        for (Nodo hijo : hijos.values()) {
            if (hijo.prediccion == null) { mismaClase = false; break; }
            if (unica == null) unica = hijo.prediccion;
            else if (!unica.equals(hijo.prediccion)) { mismaClase = false; break; }
        }
        if (mismaClase && unica != null) {
            Nodo hoja = new Nodo();
            hoja.prediccion = unica;
            hoja.mayoria = unica;
            return hoja;
        }
        Nodo copia = new Nodo();
        copia.atributo = nodo.atributo;
        copia.mayoria = nodo.mayoria;
        copia.ramas = hijos;
        return copia;
    }

    /** Comprueba que dos arboles clasifican igual todas las filas. */
    public static boolean mismasPredicciones(Nodo a, Nodo b, List<String[]> datos) {
        for (String[] fila : datos) {
            Map<String, String> caso = new LinkedHashMap<>();
            for (int i = 0; i < CABECERA.length; i++) {
                caso.put(CABECERA[i], fila[i]);
            }
            if (!predecir(a, caso).equals(predecir(b, caso))) return false;
        }
        return true;
    }

    private static int columnaDe(String atributo) {
        if (atributo == null) {
            throw new IllegalArgumentException("El atributo no puede ser null");
        }
        for (int i = 0; i < CABECERA.length; i++) {
            if (CABECERA[i].equals(atributo)) return i;
        }
        throw new IllegalArgumentException("Atributo desconocido: " + atributo);
    }

    private static boolean esRecomendar(String texto) {
        String v = texto.trim().toLowerCase(Locale.ROOT);
        return v.equals("recomendar") || v.equals("si") || v.equals("s");
    }

    /** Imprime el arbol con el mismo formato de la guia. */
    public static void imprimirArbol(Nodo nodo, String prefijo, boolean ultimo) {
        if (nodo == null) return;
        String nombre = nodo.prediccion != null
                ? "Hoja: " + nodo.prediccion : "" + nodo.atributo + "?";
        System.out.println(prefijo + (ultimo ? "\\-- " : "|-- ") + nombre);
        if (nodo.prediccion == null) {
            List<Map.Entry<String, Nodo>> entradas = new ArrayList<>(nodo.ramas.entrySet());
            String nuevoPrefijo = prefijo + (ultimo ? "    " : "|   ");
            for (int i = 0; i < entradas.size(); i++) {
                Map.Entry<String, Nodo> entrada = entradas.get(i);
                boolean esUltima = i == entradas.size() - 1;
                System.out.println(nuevoPrefijo + (esUltima ? "\\-- " : "|-- ")
                        + entrada.getKey() + ":");
                imprimirArbol(entrada.getValue(), nuevoPrefijo + "    ", esUltima);
            }
        }
    }

    /** Cuenta aciertos usando los mismos datos de entrenamiento. */
    public static int aciertos(Nodo arbol, List<String[]> datos) {
        int aciertos = 0;
        for (String[] fila : datos) {
            Map<String, String> caso = new LinkedHashMap<>();
            for (int i = 0; i < CABECERA.length; i++) {
                caso.put(CABECERA[i], fila[i]);
            }
            if (predecir(arbol, caso).equals(fila[COL_OBJETIVO])) aciertos++;
        }
        return aciertos;
    }

    // ------------------------------------------------------------------
    // PASO 5: ejecucion principal
    // ------------------------------------------------------------------

    public static void main(String[] args) {
        Path carpeta = args.length > 0 ? Paths.get(args[0]) : Paths.get("data");
        List<String[]> datos = crearInteracciones(carpeta);

        long positivas = datos.stream().filter(f -> esRecomendar(f[COL_OBJETIVO])).count();
        System.out.println("Registros de entrenamiento: " + datos.size() + " (interacciones.csv)");
        System.out.println("Clases: " + positivas + " Recomendar / "
                + (datos.size() - positivas) + " " + NO_RECOMENDAR);
        System.out.printf("Entropia Inicial: %.4f bits%n", calcularEntropia(datos));
        System.out.println("Excluidos: guardado_favoritos y minutos_vistos "
                + "(se miden despues de recomendar)");

        System.out.println("\nGanancias por predictor:");
        for (String atributo : PREDICTORES) {
            System.out.printf("  Ganancia(%s): %.4f bits  H(S|A)=%.4f%n",
                    atributo, ganancia(datos, atributo), entropiaCondicionada(datos, atributo));
        }

        String mejor = elegirMejorAtributo(datos, Arrays.asList(PREDICTORES));
        System.out.println("\nMejor atributo (raiz): " + mejor);

        List<String> predictores = Arrays.asList(PREDICTORES);
        Nodo arbol = construirArbolID3(datos, predictores);
        System.out.println("\nArbol entrenado:");
        imprimirArbol(arbol, "", true);
        System.out.println("\nNodos: " + contarNodos(arbol)
                + ", hojas: " + contarHojas(arbol));

        Nodo podado = podar(arbol);
        System.out.println("\nArbol podado (subarboles de una sola clase colapsados):");
        imprimirArbol(podado, "", true);
        System.out.println("\nNodos: " + contarNodos(podado)
                + ", hojas: " + contarHojas(podado));
        System.out.println("Predicciones iguales que el arbol completo: "
                + mismasPredicciones(arbol, podado, datos));

        Map<String, String> caso = new LinkedHashMap<>();
        caso.put("coincide_genero", "SI");
        caso.put("actor_favorito_presente", "SI");
        caso.put("duracion", "Corta");
        caso.put("edad", "Adulto");
        caso.put("genero_pelicula", "ACCION");
        System.out.println("\nPrediccion (Adulto, ACCION, coincide_genero=SI, "
                + "actor_favorito_presente=SI, duracion Corta): " + predecir(podado, caso));

        Map<String, String> caso2 = new LinkedHashMap<>();
        caso2.put("coincide_genero", "NO");
        caso2.put("genero_pelicula", "TERROR");
        System.out.println("Prediccion (TERROR, sin coincidencia de genero): "
                + predecir(podado, caso2));

        System.out.println("\nComprobacion con los mismos datos: "
                + aciertos(arbol, datos) + "/" + datos.size() + " predicciones correctas");
        System.out.println("Arbol podado, con los mismos datos: "
                + aciertos(podado, datos) + "/" + datos.size() + " predicciones correctas");
        System.out.println("Es acierto sobre ENTRENAMIENTO, no una estimacion de rendimiento real.");

        // Division estricta: el perfil de prueba se calcula solo con entrenamiento.
        Set<Integer> idsEntrenamiento = new TreeSet<>();
        for (int id = 1; id <= TAMANO_ENTRENAMIENTO; id++) idsEntrenamiento.add(id);
        Division division = dividir(crearInteracciones(carpeta, idsEntrenamiento));
        Nodo arbolTrain = construirArbolID3(division.entrenamiento, predictores);
        Nodo podadoTrain = podar(arbolTrain);

        System.out.println("\nDivision entrenamiento/prueba (800/200):");
        System.out.println("Los predictores de prueba se calculan solo con las 800 filas de entrenamiento.");
        System.out.println("Entrenamiento: " + division.entrenamiento.size()
                + " filas, prueba: " + division.prueba.size() + " filas");
        System.out.println("Arbol completo: " + contarNodos(arbolTrain) + " nodos, "
                + aciertos(arbolTrain, division.entrenamiento) + "/"
                + division.entrenamiento.size() + " entrenamiento, "
                + aciertos(arbolTrain, division.prueba) + "/" + division.prueba.size() + " prueba");
        System.out.println("Arbol podado: " + contarNodos(podadoTrain) + " nodos, "
                + aciertos(podadoTrain, division.entrenamiento) + "/"
                + division.entrenamiento.size() + " entrenamiento, "
                + aciertos(podadoTrain, division.prueba) + "/" + division.prueba.size() + " prueba");
    }
}
