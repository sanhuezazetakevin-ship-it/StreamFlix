package streamflix;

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
 */
public class ArbolDecision {
    private static final int DURACION_MAXIMA_INFANTIL = 100;

    private final RepositorioStreamFlix repositorio;
    private final NodoDecision raiz;

    public ArbolDecision(RepositorioStreamFlix repositorio) {
        this.repositorio = repositorio;
        this.raiz = construirArbol();
    }

    public boolean recomendar(Usuario usuario, Pelicula pelicula) {
        return evaluar(raiz, usuario, pelicula);
    }

    private boolean evaluar(NodoDecision nodo, Usuario usuario, Pelicula pelicula) {
        if (nodo.esHoja()) return nodo.isRecomendar();
        boolean respuesta = nodo.getCondicion().evaluar(usuario, pelicula, repositorio);
        return evaluar(respuesta ? nodo.getSi() : nodo.getNo(), usuario, pelicula);
    }

    private NodoDecision construirArbol() {
        NodoDecision recomendar = NodoDecision.hoja(true, "Recomendar");
        NodoDecision noRecomendar = NodoDecision.hoja(false, "No recomendar una pelicula");

        // ---------- Ruta de menores de 13 anos ----------
        NodoDecision duracionCorta = NodoDecision.decision(
                "Dura menos de 100 min?",
                (usuario, pelicula, repo) -> pelicula.getDuracionMin() < DURACION_MAXIMA_INFANTIL,
                recomendar,
                noRecomendar);

        NodoDecision generoInfantil = NodoDecision.decision(
                "Genero infantil (animacion o comedia familiar)?",
                (usuario, pelicula, repo) -> pelicula.esInfantil(),
                duracionCorta,
                noRecomendar);

        NodoDecision clasificacionApta = NodoDecision.decision(
                "Clasificacion G o PG?",
                (usuario, pelicula, repo) -> pelicula.getClasificacion().esAptaParaMenorDe13(),
                generoInfantil,
                noRecomendar);

        // ---------- Ruta de 13 anos o mas ----------
        // Ruta 2 con genero favorito: idioma favorito O epoca y pais favoritos.
        // El idioma solo basta; si no coincide, se revisa epoca y pais.
        NodoDecision epocaYPais = NodoDecision.decision(
                "Epoca y pais favoritos?",
                (usuario, pelicula, repo) -> coincideEpocaYPais(usuario, pelicula),
                recomendar,
                noRecomendar);

        NodoDecision idiomaFavorito = NodoDecision.decision(
                "Idioma favorito?",
                (usuario, pelicula, repo) -> coincideIdiomaFavorito(usuario, pelicula),
                recomendar,
                epocaYPais);

        // Ruta 2 con genero secundario: (idioma Y actor) O epoca y pais.
        NodoDecision idiomaYActorOEpocaPais = NodoDecision.decision(
                "(Idioma y actor favoritos) o (epoca y pais favoritos)?",
                (usuario, pelicula, repo) -> (coincideIdiomaFavorito(usuario, pelicula)
                        && contieneActorFavorito(usuario, pelicula))
                        || coincideEpocaYPais(usuario, pelicula),
                recomendar,
                noRecomendar);

        NodoDecision esSecundario = NodoDecision.decision(
                "Genero secundario?",
                (usuario, pelicula, repo) -> repo.generoSecundario(usuario.getId())
                        .map(genero -> genero == pelicula.getGenero())
                        .orElse(false),
                idiomaYActorOEpocaPais,
                noRecomendar);

        NodoDecision esFavorito = NodoDecision.decision(
                "Genero favorito?",
                (usuario, pelicula, repo) -> repo.generoFavorito(usuario.getId())
                        .map(genero -> genero == pelicula.getGenero())
                        .orElse(false),
                idiomaFavorito,
                esSecundario);

        NodoDecision reglaEdad = NodoDecision.decision(
                "Menor de 17 con clasificacion R o NC-17?",
                (usuario, pelicula, repo) -> usuario.getEdad() < 17
                        && pelicula.getClasificacion().esRestringida(),
                noRecomendar,
                esFavorito);

        return NodoDecision.decision(
                "Edad < 13?",
                (usuario, pelicula, repo) -> usuario.getEdad() < 13,
                clasificacionApta,
                reglaEdad);
    }

    /** El idioma favorito vive en Preferencias; "(sin definir)" no cuenta como favorito. */
    private boolean coincideIdiomaFavorito(Usuario usuario, Pelicula pelicula) {
        return repositorio.buscarPreferencias(usuario.getId())
                .map(Preferencias::getIdiomaFavorito)
                .filter(idioma -> !Preferencias.SIN_DEFINIR.equals(idioma))
                .map(idioma -> idioma.equalsIgnoreCase(pelicula.getIdiomaOriginal()))
                .orElse(false);
    }

    /** La comparacion real con los nombres de actores usa el metodo de Pelicula. */
    private boolean contieneActorFavorito(Usuario usuario, Pelicula pelicula) {
        return repositorio.buscarPreferencias(usuario.getId())
                .map(Preferencias::getActorFavorito)
                .filter(actor -> !Preferencias.SIN_DEFINIR.equals(actor))
                .map(pelicula::contieneActor)
                .orElse(false);
    }

    /** Epoca y pais favoritos se calculan solo con interacciones positivas. */
    private boolean coincideEpocaYPais(Usuario usuario, Pelicula pelicula) {
        boolean mismaEpoca = repositorio.epocaFavorita(usuario.getId())
                .map(epoca -> epoca == pelicula.getEpoca())
                .orElse(false);
        boolean mismoPais = repositorio.paisFavorito(usuario.getId())
                .map(pais -> pais.equalsIgnoreCase(pelicula.getPaisOrigen()))
                .orElse(false);
        return mismaEpoca && mismoPais;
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
