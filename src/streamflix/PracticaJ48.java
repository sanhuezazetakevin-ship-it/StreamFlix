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
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import weka.classifiers.evaluation.Evaluation;
import weka.classifiers.trees.J48;
import weka.core.Attribute;
import weka.core.DenseInstance;
import weka.core.Instance;
import weka.core.Instances;
import weka.core.Utils;

/**
 * Guia practica de J48 aplicada a StreamFlix.
 *
 * La guia pide configurar y entrenar el algoritmo con Weka, no programarlo
 * desde cero. Por eso esta clase solo prepara los datos y usa
 * weka.classifiers.trees.J48:
 *
 *   PASO 1  Preparar los 1000 registros reales de interacciones.csv.
 *   PASO 2  Convertirlos en Instances de Weka (edad y duracion numericos).
 *   PASO 3  Configurar J48: sin desactivar la poda, minNumObj=1,
 *           confidenceFactor=0.25 y buildClassifier().
 *   PASO 4  Imprimir el arbol, evaluarlo y predecir un caso nuevo.
 *   PASO 5  Repetir con 3 configuraciones y comparar los resultados.
 *
 * J48 es la implementacion de C4.5: usa ganancia de razon, acepta umbrales
 * numericos y poda el arbol. La etiqueta sale de Interaccion.esPositiva()
 * (visto y calificacion 4 o 5), no del modelo que luego se entrena.
 *
 * Se excluyen "guardado_favoritos", "minutos_vistos" y "calificacion" porque
 * no se conocen antes de recomendar o porque definen la etiqueta.
 *
 * Los dos predictores que viven en Preferencias (coincide_genero y
 * actor_favorito_presente) se calculan por fila con "leave one out": se
 * usan las demas interacciones del mismo usuario, SIN la fila actual.
 * Con la division 800/200, las filas de prueba usan solo las 800 de
 * entrenamiento, asi ninguna etiqueta de prueba se filtra a si misma.
 */
public class PracticaJ48 {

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
     * edad y duracion se pasan como numeros para que J48 pueda decidir
     * umbrales, una de las mejoras de C4.5 sobre ID3.
     */
    static final String[] PREDICTORES = {
        "edad", "genero_pelicula", "duracion",
        "coincide_genero", "actor_favorito_presente"
    };

    /** Se deriva de la cabecera para que no se desincronice si cambia el tablero. */
    static final int COL_OBJETIVO = CABECERA.length - 1;  // columna "resultado"

    /** Division determinista: id 1..800 entrenamiento, 801..1000 prueba. */
    static final int TAMANO_ENTRENAMIENTO = 800;

    private static final String SI = "SI";
    private static final String NO = "NO";
    private static final int SEMILLA = 20260320;
    private static final int PLIEGUES = 10;
    private static final double LOG_2 = Math.log(2.0);
    private static final double EPSILON = 1e-9;

    /** Las dos particiones usadas para medir rendimiento con datos no vistos. */
    static class Division {
        final List<String[]> entrenamiento;
        final List<String[]> prueba;

        Division(List<String[]> entrenamiento, List<String[]> prueba) {
            this.entrenamiento = entrenamiento;
            this.prueba = prueba;
        }
    }

    /** Una de las 3 configuraciones del experimento final de la guia. */
    static class Configuracion {
        final String nombre;
        final boolean sinPoda;
        final int minObjetos;
        final float confianza;

        Configuracion(String nombre, boolean sinPoda, int minObjetos, float confianza) {
            this.nombre = Objects.requireNonNull(nombre, "El nombre no puede ser null");
            this.sinPoda = sinPoda;
            this.minObjetos = minObjetos;
            this.confianza = confianza;
        }

        J48 crear() {
            if (minObjetos < 1) {
                throw new IllegalArgumentException("minNumObj debe ser al menos 1");
            }
            // Weka rechaza cambiar la confianza si la poda esta desactivada.
            if (sinPoda && Float.compare(confianza, 0.25f) != 0) {
                throw new IllegalArgumentException(
                        "Un arbol sin poda debe usar confidenceFactor=0.25");
            }
            J48 j48 = new J48();
            j48.setUnpruned(sinPoda);
            j48.setMinNumObj(minObjetos);
            j48.setConfidenceFactor(confianza);
            return j48;
        }
    }

    /** Configuracion exacta pedida en la guia para el arbol principal. */
    static J48 crearJ48Guiado() {
        J48 j48 = new J48();
        j48.setUnpruned(false);
        j48.setMinNumObj(1);
        j48.setConfidenceFactor(0.25f);
        return j48;
    }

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
                String.valueOf(usuario.getEdad()),
                pelicula.getGenero().name(),
                String.valueOf(pelicula.getDuracionMin()),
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

    /** Categoria informativa de la columna excluida minutos_vistos. */
    private static String categoriaMinutos(int vistos, int duracion) {
        if (vistos <= 0) return "Ninguno";
        if (vistos < duracion / 2) return "Poco";
        if (vistos < duracion) return "Parcial";
        return "Completo";
    }

    private static String siNo(boolean valor) {
        return valor ? SI : NO;
    }

    // ------------------------------------------------------------------
    // Instances de Weka
    // ------------------------------------------------------------------

    /**
     * Solo entran los 5 predictores y la clase. La tabla original tiene
     * columnas de control y columnas excluidas; Weka no las ve.
     */
    public static Instances crearInstances(List<String[]> filas) {
        Objects.requireNonNull(filas, "La lista de filas no puede ser null");
        if (filas.isEmpty()) {
            throw new IllegalArgumentException("No hay filas para construir Instances");
        }

        List<String> generos = new ArrayList<>();
        for (Genero genero : Genero.values()) generos.add(genero.name());

        ArrayList<Attribute> atributos = new ArrayList<>();
        atributos.add(new Attribute("edad"));
        atributos.add(new Attribute("genero_pelicula", generos));
        atributos.add(new Attribute("duracion"));
        atributos.add(new Attribute("coincide_genero", Arrays.asList(SI, NO)));
        atributos.add(new Attribute("actor_favorito_presente", Arrays.asList(SI, NO)));
        atributos.add(new Attribute("resultado", Arrays.asList(NO_RECOMENDAR, RECOMENDAR)));

        Instances datos = new Instances("StreamFlix_J48", atributos, filas.size());
        datos.setClassIndex(atributos.size() - 1);
        for (String[] fila : filas) {
            datos.add(crearInstancia(datos, fila));
        }
        return datos;
    }

    private static Instance crearInstancia(Instances datos, String[] fila) {
        double[] valores = new double[datos.numAttributes()];
        for (int i = 0; i < datos.numAttributes(); i++) {
            Attribute atributo = datos.attribute(i);
            valores[i] = codificar(atributo, fila[columnaDe(atributo.name())]);
        }
        return new DenseInstance(1.0, valores);
    }

    /** Caso nuevo: la clase queda como missing, igual que pide la guia. */
    public static Instance crearCasoNuevo(Instances datos, Map<String, String> caso) {
        Objects.requireNonNull(datos, "Las Instances no pueden ser null");
        Objects.requireNonNull(caso, "El caso nuevo no puede ser null");

        double[] valores = new double[datos.numAttributes()];
        for (int i = 0; i < datos.numAttributes(); i++) {
            Attribute atributo = datos.attribute(i);
            if (i == datos.classIndex()) {
                valores[i] = Utils.missingValue();
            } else {
                String texto = caso.get(atributo.name());
                if (texto == null) {
                    throw new IllegalArgumentException("Falta el predictor: " + atributo.name());
                }
                valores[i] = codificar(atributo, texto);
            }
        }
        Instance instancia = new DenseInstance(1.0, valores);
        instancia.setDataset(datos);
        return instancia;
    }

    private static double codificar(Attribute atributo, String texto) {
        Objects.requireNonNull(texto, "El valor no puede ser null");
        if (atributo.isNumeric()) return Double.parseDouble(texto);

        int indice = atributo.indexOfValue(texto);
        if (indice < 0) {
            throw new IllegalArgumentException(
                    "Valor no previsto en " + atributo.name() + ": " + texto);
        }
        return indice;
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

    // ------------------------------------------------------------------
    // Informes
    // ------------------------------------------------------------------

    private static void imprimirEvaluacion(String titulo, Evaluation evaluacion,
                                           Instances datos) {
        int indicePositivo = datos.classAttribute().indexOfValue(RECOMENDAR);
        System.out.println("\n" + titulo + ":");
        System.out.println("  Correctos: " + (int) evaluacion.correct()
                + "/" + (int) evaluacion.numInstances());
        System.out.printf(Locale.ROOT, "  Accuracy: %.4f%n",
                evaluacion.pctCorrect() / 100.0);
        System.out.printf(Locale.ROOT, "  Precision(Recomendar): %.4f%n",
                evaluacion.precision(indicePositivo));
        System.out.printf(Locale.ROOT, "  Recall(Recomendar): %.4f%n",
                evaluacion.recall(indicePositivo));
        System.out.printf(Locale.ROOT, "  F1(Recomendar): %.4f%n",
                evaluacion.fMeasure(indicePositivo));

        double[][] matriz = evaluacion.confusionMatrix();
        System.out.println("  Matriz de confusion [filas=real, columnas=predicho]:");
        System.out.println("    Columnas: " + datos.classAttribute().value(0)
                + " | " + datos.classAttribute().value(1));
        for (int real = 0; real < matriz.length; real++) {
            System.out.printf(Locale.ROOT, "    %s: %.0f %.0f%n",
                    datos.classAttribute().value(real), matriz[real][0], matriz[real][1]);
        }
    }

    /** Cuenta niveles de decision del texto que imprime J48 (raiz = 1). */
    static int profundidadArbol(String texto) {
        int maxima = 0;
        for (String linea : texto.split("\\R")) {
            if (!linea.contains(" = ") && !linea.contains(" <= ")) continue;
            String resto = linea;
            int nivel = 1;
            while (resto.startsWith("|   ") || resto.startsWith("    ")) {
                nivel++;
                resto = resto.substring(4);
            }
            maxima = Math.max(maxima, nivel);
        }
        return maxima;
    }

    private static String predecir(J48 modelo, Instances datos, Instance caso) throws Exception {
        return datos.classAttribute().value((int) modelo.classifyInstance(caso));
    }

    // ------------------------------------------------------------------
    // PASO final: ejecucion principal
    // ------------------------------------------------------------------

    public static void main(String[] args) throws Exception {
        Path carpeta = args.length > 0 ? Paths.get(args[0]) : Paths.get("data");
        List<String[]> filas = crearInteracciones(carpeta);

        long positivas = filas.stream().filter(f -> esRecomendar(f[COL_OBJETIVO])).count();
        System.out.println("J48 con Weka aplicado a StreamFlix");
        System.out.println("Registros: " + filas.size() + " (interacciones.csv)");
        System.out.println("Clases: " + positivas + " Recomendar / "
                + (filas.size() - positivas) + " " + NO_RECOMENDAR);
        System.out.printf(Locale.ROOT, "Entropia inicial (1000 filas): %.4f bits%n",
                calcularEntropia(filas));
        System.out.println("Predictores: " + String.join(", ", PREDICTORES));
        System.out.println("Edad y duracion: atributos numericos; J48 usa ganancia de razon y poda.");
        System.out.println("Excluidos: guardado_favoritos, minutos_vistos y calificacion.");

        Set<Integer> idsEntrenamiento = new TreeSet<>();
        for (int id = 1; id <= TAMANO_ENTRENAMIENTO; id++) idsEntrenamiento.add(id);
        Division division = dividir(crearInteracciones(carpeta, idsEntrenamiento));
        Instances tren = crearInstances(division.entrenamiento);
        Instances prueba = crearInstances(division.prueba);

        System.out.println("\nDivision entrenamiento/prueba (800/200):");
        System.out.println("Los predictores de prueba se calculan solo con las 800 filas de entrenamiento.");
        System.out.printf(Locale.ROOT, "Entropia del entrenamiento: %.4f bits%n",
                calcularEntropia(division.entrenamiento));
        System.out.println("Atributos Weka: " + tren.numAttributes()
                + " (5 predictores + clase)");

        Configuracion guiada = new Configuracion(
                "Guiada: poda activada, minNumObj=1, confidenceFactor=0.25",
                false, 1, 0.25f);
        J48 modelo = crearJ48Guiado();
        modelo.buildClassifier(tren);

        String textoModelo = modelo.toString();
        System.out.println("\nArbol J48 entrenado:");
        System.out.println(textoModelo);
        System.out.println("Nodos: " + (int) modelo.measureTreeSize()
                + ", hojas: " + (int) modelo.measureNumLeaves()
                + ", profundidad: " + profundidadArbol(textoModelo));

        Evaluation evalTren = new Evaluation(tren);
        evalTren.evaluateModel(modelo, tren);
        imprimirEvaluacion("Evaluacion sobre entrenamiento (800 filas)", evalTren, tren);

        Evaluation evalPrueba = new Evaluation(tren);
        evalPrueba.evaluateModel(modelo, prueba);
        imprimirEvaluacion("Evaluacion sobre prueba (200 filas no vistas)", evalPrueba, tren);

        Evaluation evalCruzada = new Evaluation(tren);
        evalCruzada.crossValidateModel(crearJ48Guiado(), tren, PLIEGUES, new Random(SEMILLA));
        imprimirEvaluacion("Validacion cruzada (" + PLIEGUES + " pliegues sobre 800 filas)",
                evalCruzada, tren);

        Map<String, String> caso = new LinkedHashMap<>();
        caso.put("edad", "24");
        caso.put("genero_pelicula", "ACCION");
        caso.put("duracion", "95");
        caso.put("coincide_genero", SI);
        caso.put("actor_favorito_presente", SI);
        Instance nuevo = crearCasoNuevo(tren, caso);

        System.out.println("\nCaso nuevo: edad=24, genero=ACCION, duracion=95, "
                + "coincide_genero=SI, actor_favorito_presente=SI");
        System.out.println("Prediccion: " + predecir(modelo, tren, nuevo));
        double[] distribucion = modelo.distributionForInstance(nuevo);
        System.out.printf(Locale.ROOT, "Distribucion: %s=%.4f, %s=%.4f%n",
                NO_RECOMENDAR, distribucion[0], RECOMENDAR, distribucion[1]);

        Configuracion[] configuraciones = {
            guiada,
            new Configuracion("Poda mas fuerte: poda activada, minNumObj=20, confidenceFactor=0.25",
                    false, 20, 0.25f),
            new Configuracion("Sin poda: unpruned=true, minNumObj=1, confidenceFactor=0.25",
                    true, 1, 0.25f)
        };

        System.out.println("\nExperimento: 3 configuraciones J48 (800 entrenamiento / 200 prueba):");
        for (Configuracion configuracion : configuraciones) {
            J48 arbol = configuracion.crear();
            arbol.buildClassifier(tren);
            Evaluation evaluacion = new Evaluation(tren);
            evaluacion.evaluateModel(arbol, prueba);
            String textoArbol = arbol.toString();
            int indicePositivo = tren.classAttribute().indexOfValue(RECOMENDAR);

            System.out.println("  " + configuracion.nombre);
            System.out.printf(Locale.ROOT,
                    "    nodos=%.0f hojas=%.0f profundidad=%d aciertos_prueba=%d/%d "
                            + "accuracy=%.4f F1=%.4f caso_nuevo=%s%n",
                    arbol.measureTreeSize(), arbol.measureNumLeaves(),
                    profundidadArbol(textoArbol), (int) evaluacion.correct(),
                    (int) evaluacion.numInstances(), evaluacion.pctCorrect() / 100.0,
                    evaluacion.fMeasure(indicePositivo), predecir(arbol, tren, nuevo));
        }
    }
}
