package streamflix;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Preferencias del usuario.
 *
 * El profesor indico que el genero favorito, el genero secundario, el idioma
 * y el actor favoritos salen de la interaccion del usuario con la pelicula.
 * Por eso viven en esta clase y no en Usuario: se generan al recorrer el
 * historial de Interacciones y cruzarlo con el catalogo de Peliculas.
 */
public class Preferencias {
    public static final String SIN_DEFINIR = "(sin definir)";

    private final int idUsuario; // FK -> Usuario, y clave de esta tabla
    private Genero generoFavorito;
    private Genero generoSecundario;
    private String idiomaFavorito;
    private String actorFavorito;
    private String fechaCalculo;

    public Preferencias(int idUsuario) {
        this(idUsuario, null, null, SIN_DEFINIR, SIN_DEFINIR, LocalDate.now().toString());
    }

    public Preferencias(int idUsuario, Genero generoFavorito, Genero generoSecundario,
                        String idiomaFavorito, String actorFavorito, String fechaCalculo) {
        if (idUsuario <= 0) {
            throw new IllegalArgumentException("FK id_usuario invalida: " + idUsuario);
        }
        this.idUsuario = idUsuario;
        this.generoFavorito = generoFavorito;
        this.generoSecundario = generoSecundario;
        this.idiomaFavorito = nuloSiVacio(idiomaFavorito);
        this.actorFavorito = nuloSiVacio(actorFavorito);
        this.fechaCalculo = nuloSiVacio(fechaCalculo) == null
                ? LocalDate.now().toString() : fechaCalculo;
    }

    public int getIdUsuario() { return idUsuario; }

    public Genero getGeneroFavorito() { return generoFavorito; }

    public Genero getGeneroSecundario() { return generoSecundario; }

    public String getIdiomaFavorito() {
        return idiomaFavorito == null ? SIN_DEFINIR : idiomaFavorito;
    }

    public String getActorFavorito() {
        return actorFavorito == null ? SIN_DEFINIR : actorFavorito;
    }

    public String getFechaCalculo() { return fechaCalculo; }

    public void setGeneroFavorito(Genero generoFavorito) { this.generoFavorito = generoFavorito; }

    public void setGeneroSecundario(Genero generoSecundario) { this.generoSecundario = generoSecundario; }

    public void setIdiomaFavorito(String idiomaFavorito) {
        this.idiomaFavorito = nuloSiVacio(idiomaFavorito);
    }

    public void setActorFavorito(String actorFavorito) {
        this.actorFavorito = nuloSiVacio(actorFavorito);
    }

    public void setFechaCalculo(String fechaCalculo) {
        this.fechaCalculo = nuloSiVacio(fechaCalculo) == null
                ? LocalDate.now().toString() : fechaCalculo;
    }

    /**
     * Calcula los favoritos desde el historial del usuario y el catalogo.
     *
     * Reglas del dataset:
     *  - Solo cuentan las interacciones vistas con calificacion 4 o 5.
     *  - Genero favorito y secundario se ordenan por positivas, promedio y total.
     *  - Idioma y actor son favoritos solo con al menos DOS calificaciones positivas.
     */
    public void calcularDesde(List<Interaccion> historial, Map<Integer, Pelicula> catalogo) {
        Map<Genero, List<Integer>> notasPorGenero = new EnumMap<>(Genero.class);
        Map<String, List<Integer>> notasPorIdioma = new HashMap<>();
        Map<String, List<Integer>> notasPorActor = new HashMap<>();

        for (Interaccion interaccion : historial) {
            if (!interaccion.esPositiva()) continue;
            Pelicula pelicula = catalogo.get(interaccion.getIdPelicula());
            if (pelicula == null) continue; // la llave foranea ya se valido al cargar

            if (pelicula.getGenero() != null) {
                notasPorGenero.computeIfAbsent(pelicula.getGenero(), k -> new ArrayList<>())
                        .add(interaccion.getCalificacion());
            }
            String idioma = nuloSiVacio(pelicula.getIdiomaOriginal());
            if (idioma != null) {
                notasPorIdioma.computeIfAbsent(idioma, k -> new ArrayList<>())
                        .add(interaccion.getCalificacion());
            }
            for (String actor : pelicula.getActores()) {
                String nombre = nuloSiVacio(actor);
                if (nombre != null) {
                    notasPorActor.computeIfAbsent(nombre, k -> new ArrayList<>())
                            .add(interaccion.getCalificacion());
                }
            }
        }

        List<Genero> generos = ordenarGrupos(notasPorGenero, 1);
        this.generoFavorito = generos.isEmpty() ? null : generos.get(0);
        this.generoSecundario = generos.size() < 2 ? null : generos.get(1);

        List<String> idiomas = ordenarGrupos(notasPorIdioma, 2);
        this.idiomaFavorito = idiomas.isEmpty() ? null : idiomas.get(0);

        List<String> actores = ordenarGrupos(notasPorActor, 2);
        this.actorFavorito = actores.isEmpty() ? null : actores.get(0);

        // La fecha de calculo es metadata del registro: si viene del CSV se
        // conserva. Sobrescribirla con now() en cada recalculo hacia que la
        // columna fecha_calculo del CSV no sirviera para nada.
        if (this.fechaCalculo == null) {
            this.fechaCalculo = LocalDate.now().toString();
        }
    }

    /** Ordena por cantidad de positivas, promedio, total de notas y nombre (para desempatar). */
    public static <T> List<T> ordenarGrupos(Map<T, List<Integer>> grupos, int minimoPositivas) {
        return grupos.entrySet().stream()
                .filter(entrada -> entrada.getValue().stream().filter(nota -> nota >= 4).count()
                        >= minimoPositivas)
                .sorted((a, b) -> {
                    long positivasA = a.getValue().stream().filter(nota -> nota >= 4).count();
                    long positivasB = b.getValue().stream().filter(nota -> nota >= 4).count();
                    int comparacion = Long.compare(positivasB, positivasA);
                    if (comparacion != 0) return comparacion;

                    double promedioA = a.getValue().stream()
                            .mapToInt(Integer::intValue).average().orElse(0);
                    double promedioB = b.getValue().stream()
                            .mapToInt(Integer::intValue).average().orElse(0);
                    comparacion = Double.compare(promedioB, promedioA);
                    if (comparacion != 0) return comparacion;

                    comparacion = Integer.compare(b.getValue().size(), a.getValue().size());
                    if (comparacion != 0) return comparacion;

                    return String.valueOf(a.getKey()).compareToIgnoreCase(String.valueOf(b.getKey()));
                })
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    private static String nuloSiVacio(String texto) {
        if (texto == null) return null;
        String limpio = texto.trim();
        if (limpio.isEmpty() || "-".equals(limpio)
                || SIN_DEFINIR.equals(limpio)
                || limpio.equalsIgnoreCase("sin definir")) {
            return null;
        }
        return limpio;
    }

    @Override
    public String toString() {
        return "Preferencias{id_usuario=" + idUsuario
                + ", generoFavorito=" + generoFavorito
                + ", generoSecundario=" + generoSecundario
                + ", idiomaFavorito=" + getIdiomaFavorito()
                + ", actorFavorito=" + getActorFavorito()
                + ", fechaCalculo=" + fechaCalculo + '}';
    }
}
