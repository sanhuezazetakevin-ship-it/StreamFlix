package streamflix;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Arbol de decision FIJO del diagrama del avance 1 (Ruta 2).
 *
 * No se aprende de los datos: es el arbol inicial propuesto en el documento.
 * Las hojas solo indican Recomendar / No recomendar una pelicula.
 *
 * Ruta 2 del diagrama: para el genero favorito basta el idioma favorito o,
 * si no coincide, la epoca y el pais favoritos. Para el genero secundario se
 * exige "(idioma Y actor) O (epoca y pais)". Asi el genero favorito nunca es
 * mas exigente que el secundario. Este arbol no usa Descuento (ese
 * atributo no existe en StreamFlix) ni inventa reglas nuevas: usa los
 * favoritos calculados en Preferencias.
 *
 * Las condiciones leen un {@link Perfil} en lugar de consultar el repositorio.
 * Asi el mismo arbol puede evaluarse con el perfil completo (recomendar) o
 * con el perfil calculado sin una interaccion (evaluarLeaveOneOut).
 */
public class ArbolDecision {
    private static final int DURACION_MAXIMA_INFANTIL = 100;
    private static final int EDAD_NINO = 13;
    private static final int EDAD_RESTRINGIDA = 17;

    private final RepositorioStreamFlix repositorio;
    private final NodoDecision raiz;

    public ArbolDecision(RepositorioStreamFlix repositorio) {
        this.repositorio = Objects.requireNonNull(repositorio, "El repositorio no puede ser null");
        this.raiz = construirArbol();
    }

    public boolean recomendar(Usuario usuario, Pelicula pelicula) {
        Objects.requireNonNull(usuario, "El usuario no puede ser null");
        Objects.requireNonNull(pelicula, "La pelicula no puede ser null");
        Perfil perfil = Perfil.desdeRepositorio(repositorio, usuario.getId());
        return evaluar(raiz, usuario, pelicula, perfil);
    }

    /** Devuelve el camino recorrido hasta la hoja, para explicar la respuesta en la web. */
    public List<String> explicar(Usuario usuario, Pelicula pelicula) {
        Objects.requireNonNull(usuario, "El usuario no puede ser null");
        Objects.requireNonNull(pelicula, "La pelicula no puede ser null");
        Perfil perfil = Perfil.desdeRepositorio(repositorio, usuario.getId());
        List<String> pasos = new ArrayList<>();
        NodoDecision actual = raiz;
        while (!actual.esHoja()) {
            boolean respuesta = actual.getCondicion().evaluar(usuario, pelicula, perfil);
            pasos.add(actual.getDescripcion() + " -> " + (respuesta ? "SI" : "NO"));
            actual = respuesta ? actual.getSi() : actual.getNo();
        }
        pasos.add("Hoja: " + actual.getDescripcion());
        return pasos;
    }

    private boolean evaluar(NodoDecision nodo, Usuario usuario, Pelicula pelicula, Perfil perfil) {
        if (nodo.esHoja()) return nodo.isRecomendar();
        boolean respuesta = nodo.getCondicion().evaluar(usuario, pelicula, perfil);
        return evaluar(respuesta ? nodo.getSi() : nodo.getNo(), usuario, pelicula, perfil);
    }

    private NodoDecision construirArbol() {
        NodoDecision recomendar = NodoDecision.hoja(true, "Recomendar");
        NodoDecision noRecomendar = NodoDecision.hoja(false, "No recomendar una pelicula");

        // ---------- Ruta de menores de 13 anos ----------
        NodoDecision duracionCorta = NodoDecision.decision(
                "Dura menos de 100 min?",
                (usuario, pelicula, perfil) -> pelicula.getDuracionMin() < DURACION_MAXIMA_INFANTIL,
                recomendar,
                noRecomendar);

        NodoDecision generoInfantil = NodoDecision.decision(
                "Genero infantil (animacion o comedia familiar)?",
                (usuario, pelicula, perfil) -> pelicula.esInfantil(),
                duracionCorta,
                noRecomendar);

        NodoDecision clasificacionApta = NodoDecision.decision(
                "Clasificacion G o PG?",
                (usuario, pelicula, perfil) -> pelicula.getClasificacion().esAptaParaMenorDe13(),
                generoInfantil,
                noRecomendar);

        // ---------- Ruta de 13 anos o mas ----------
        // Ruta 2 con genero favorito: idioma favorito O epoca y pais favoritos.
        // El idioma solo basta; si no coincide, se revisa epoca y pais.
        NodoDecision epocaYPais = NodoDecision.decision(
                "Epoca y pais favoritos?",
                (usuario, pelicula, perfil) -> perfil.coincideEpocaYPais(pelicula),
                recomendar,
                noRecomendar);

        NodoDecision idiomaFavorito = NodoDecision.decision(
                "Idioma favorito?",
                (usuario, pelicula, perfil) -> perfil.coincideIdioma(pelicula),
                recomendar,
                epocaYPais);

        // Ruta 2 con genero secundario: (idioma Y actor) O epoca y pais.
        NodoDecision idiomaYActorOEpocaPais = NodoDecision.decision(
                "(Idioma y actor favoritos) o (epoca y pais favoritos)?",
                (usuario, pelicula, perfil) -> (perfil.coincideIdioma(pelicula)
                        && perfil.contieneActor(pelicula))
                        || perfil.coincideEpocaYPais(pelicula),
                recomendar,
                noRecomendar);

        NodoDecision esSecundario = NodoDecision.decision(
                "Genero secundario?",
                (usuario, pelicula, perfil) -> perfil.esGeneroSecundario(pelicula.getGenero()),
                idiomaYActorOEpocaPais,
                noRecomendar);

        NodoDecision esFavorito = NodoDecision.decision(
                "Genero favorito?",
                (usuario, pelicula, perfil) -> perfil.esGeneroFavorito(pelicula.getGenero()),
                idiomaFavorito,
                esSecundario);

        NodoDecision reglaEdad = NodoDecision.decision(
                "Menor de 17 con clasificacion R o NC-17?",
                (usuario, pelicula, perfil) -> usuario.getEdad() < EDAD_RESTRINGIDA
                        && pelicula.getClasificacion().esRestringida(),
                noRecomendar,
                esFavorito);

        return NodoDecision.decision(
                "Edad < 13?",
                (usuario, pelicula, perfil) -> usuario.getEdad() < EDAD_NINO,
                clasificacionApta,
                reglaEdad);
    }

    /**
     * Evaluacion leave one out del arbol manual sobre las 1000 interacciones.
     * Para cada fila se recalculan los favoritos del usuario SIN esa fila, se
     * recorre el mismo arbol y se compara con Interaccion.esPositiva().
     */
    public Metricas evaluarLeaveOneOut() {
        Metricas metricas = new Metricas();
        for (Interaccion actual : repositorio.getInteracciones()) {
            List<Interaccion> otros = new ArrayList<>(
                    repositorio.interaccionesDeUsuario(actual.getIdUsuario()));
            otros.removeIf(interaccion -> interaccion.getId() == actual.getId());

            Usuario usuario = repositorio.buscarUsuario(actual.getIdUsuario()).orElseThrow();
            Pelicula pelicula = repositorio.buscarPelicula(actual.getIdPelicula()).orElseThrow();
            Perfil perfil = Perfil.desdeHistorial(repositorio, usuario.getId(), otros);

            boolean predicho = evaluar(raiz, usuario, pelicula, perfil);
            metricas.registrar(predicho, actual.esPositiva());
        }
        return metricas;
    }

    /** Favoritos de un usuario, con el historial completo o con uno reducido. */
    public static final class Perfil {
        private final Preferencias preferencias;
        private final Epoca epocaFavorita;
        private final String paisFavorito;

        private Perfil(Preferencias preferencias, Epoca epocaFavorita, String paisFavorito) {
            this.preferencias = Objects.requireNonNull(preferencias, "Las preferencias no pueden ser null");
            this.epocaFavorita = epocaFavorita;
            this.paisFavorito = paisFavorito;
        }

        public static Perfil desdeRepositorio(RepositorioStreamFlix repositorio, int idUsuario) {
            Preferencias actuales = repositorio.buscarPreferencias(idUsuario).orElseGet(
                    () -> repositorio.calcularPreferencias(
                            idUsuario, repositorio.interaccionesDeUsuario(idUsuario)));
            return new Perfil(actuales,
                    repositorio.epocaFavorita(idUsuario).orElse(null),
                    repositorio.paisFavorito(idUsuario).orElse(null));
        }

        public static Perfil desdeHistorial(RepositorioStreamFlix repositorio, int idUsuario,
                                            List<Interaccion> historial) {
            return new Perfil(repositorio.calcularPreferencias(idUsuario, historial),
                    repositorio.epocaFavorita(idUsuario, historial).orElse(null),
                    repositorio.paisFavorito(idUsuario, historial).orElse(null));
        }

        boolean esGeneroFavorito(Genero genero) {
            Genero favorito = preferencias.getGeneroFavorito();
            return favorito != null && favorito == genero;
        }

        boolean esGeneroSecundario(Genero genero) {
            Genero secundario = preferencias.getGeneroSecundario();
            return secundario != null && secundario == genero;
        }

        /** "(sin definir)" no cuenta como favorito. */
        boolean coincideIdioma(Pelicula pelicula) {
            String idioma = preferencias.getIdiomaFavorito();
            return !Preferencias.SIN_DEFINIR.equals(idioma)
                    && idioma.equalsIgnoreCase(pelicula.getIdiomaOriginal());
        }

        boolean contieneActor(Pelicula pelicula) {
            String actor = preferencias.getActorFavorito();
            return !Preferencias.SIN_DEFINIR.equals(actor) && pelicula.contieneActor(actor);
        }

        boolean coincideEpocaYPais(Pelicula pelicula) {
            boolean mismaEpoca = epocaFavorita != null && epocaFavorita == pelicula.getEpoca();
            boolean mismoPais = paisFavorito != null
                    && paisFavorito.equalsIgnoreCase(pelicula.getPaisOrigen());
            return mismaEpoca && mismoPais;
        }
    }

    /** Metricas de clasificacion binaria del arbol manual. */
    public static final class Metricas {
        private int verdaderosPositivos;
        private int falsosPositivos;
        private int falsosNegativos;
        private int verdaderosNegativos;

        void registrar(boolean predicho, boolean real) {
            if (predicho && real) {
                verdaderosPositivos++;
            } else if (predicho) {
                falsosPositivos++;
            } else if (real) {
                falsosNegativos++;
            } else {
                verdaderosNegativos++;
            }
        }

        public int getTotal() {
            return verdaderosPositivos + falsosPositivos + falsosNegativos + verdaderosNegativos;
        }

        public int getVerdaderosPositivos() { return verdaderosPositivos; }

        public int getFalsosPositivos() { return falsosPositivos; }

        public int getFalsosNegativos() { return falsosNegativos; }

        public int getVerdaderosNegativos() { return verdaderosNegativos; }

        public double accuracy() {
            return (double) (verdaderosPositivos + verdaderosNegativos) / getTotal();
        }

        public double precision() {
            int denom = verdaderosPositivos + falsosPositivos;
            return denom == 0 ? 0.0 : (double) verdaderosPositivos / denom;
        }

        public double recall() {
            int denom = verdaderosPositivos + falsosNegativos;
            return denom == 0 ? 0.0 : (double) verdaderosPositivos / denom;
        }

        public double f1() {
            double p = precision();
            double r = recall();
            return (p + r) == 0.0 ? 0.0 : 2.0 * p * r / (p + r);
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT,
                    "Accuracy=%.4f Precision=%.4f Recall=%.4f F1=%.4f",
                    accuracy(), precision(), recall(), f1());
        }
    }

    public int contarNodos() {
        return contarNodos(raiz);
    }

    private int contarNodos(NodoDecision nodo) {
        if (nodo == null) return 0;
        return 1 + contarNodos(nodo.getSi()) + contarNodos(nodo.getNo());
    }

    public int contarHojas() {
        return contarHojas(raiz);
    }

    private int contarHojas(NodoDecision nodo) {
        if (nodo == null) return 0;
        if (nodo.esHoja()) return 1;
        return contarHojas(nodo.getSi()) + contarHojas(nodo.getNo());
    }

    public void imprimirArbol() {
        imprimirArbol(raiz, "", true);
    }

    private void imprimirArbol(NodoDecision nodo, String prefijo, boolean esUltimo) {
        if (nodo == null) return;
        System.out.println(prefijo + (esUltimo ? "\\-- " : "|-- ") + nodo.getDescripcion());
        if (!nodo.esHoja()) {
            String nuevoPrefijo = prefijo + (esUltimo ? "    " : "|   ");
            imprimirArbol(nodo.getSi(), nuevoPrefijo, false);
            imprimirArbol(nodo.getNo(), nuevoPrefijo, true);
        }
    }
}
