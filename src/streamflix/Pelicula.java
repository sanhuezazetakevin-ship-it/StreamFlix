package streamflix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Pelicula del catalogo. Ademas de los datos originales guarda el idioma
 * original y la lista de actores (separados por | en el CSV).
 */
public class Pelicula {
    private final int idPelicula;
    private final String titulo;
    private final Genero genero;
    private final int duracionMin;
    private final Clasificacion clasificacion;
    private final int anio;
    private final String paisOrigen;
    private final String casaProductora;
    private final String idiomaOriginal;
    private final List<String> actores;

    public Pelicula(int idPelicula, String titulo, Genero genero, int duracionMin,
                    Clasificacion clasificacion, int anio, String paisOrigen,
                    String casaProductora, String idiomaOriginal, List<String> actores) {
        if (idPelicula <= 0) {
            throw new IllegalArgumentException("Id de pelicula invalido: " + idPelicula);
        }
        if (duracionMin <= 0) {
            throw new IllegalArgumentException("Duracion invalida: " + duracionMin);
        }
        if (anio < 1900 || anio > 2100) {
            throw new IllegalArgumentException("Ano invalido: " + anio);
        }
        this.idPelicula = idPelicula;
        this.titulo = Objects.requireNonNull(titulo, "El titulo no puede ser null");
        this.genero = Objects.requireNonNull(genero, "El genero no puede ser null");
        this.duracionMin = duracionMin;
        this.clasificacion = Objects.requireNonNull(clasificacion,
                "La clasificacion no puede ser null");
        this.anio = anio;
        this.paisOrigen = Objects.requireNonNull(paisOrigen, "El pais no puede ser null");
        this.casaProductora = Objects.requireNonNull(casaProductora,
                "La casa productora no puede ser null");
        this.idiomaOriginal = Objects.requireNonNull(idiomaOriginal,
                "El idioma original no puede ser null");
        this.actores = actores == null ? new ArrayList<>() : new ArrayList<>(actores);
    }

    public int getId() { return idPelicula; }

    public int getIdPelicula() { return idPelicula; }

    public String getTitulo() { return titulo; }

    public Genero getGenero() { return genero; }

    public int getDuracionMin() { return duracionMin; }

    public Clasificacion getClasificacion() { return clasificacion; }

    public int getAnio() { return anio; }

    public String getPais() { return paisOrigen; }

    public String getPaisOrigen() { return paisOrigen; }

    public String getCasaProductora() { return casaProductora; }

    public String getIdiomaOriginal() { return idiomaOriginal; }

    public List<String> getActores() {
        return Collections.unmodifiableList(actores);
    }

    public Epoca getEpoca() {
        return Epoca.desdeAnio(anio);
    }

    public boolean esInfantil() {
        return genero != null && genero.esInfantil();
    }

    /** Indica si el actor aparece en el reparto (comparacion sin distincion de mayusculas). */
    public boolean contieneActor(String actor) {
        if (actor == null || actor.trim().isEmpty()) return false;
        for (String nombre : actores) {
            if (nombre.equalsIgnoreCase(actor.trim())) return true;
        }
        return false;
    }

    /** Seguridad por edad: G y PG para menores de 13; ninguna R o NC-17 para menores de 17. */
    public boolean esAptaPara(int edad) {
        if (edad < 13) return clasificacion.esAptaParaMenorDe13();
        if (edad < 17) return !clasificacion.esRestringida();
        return true;
    }

    @Override
    public String toString() {
        return "Pelicula{id=" + idPelicula + ", " + titulo + ", " + genero
                + ", " + duracionMin + " min, " + clasificacion + ", " + anio
                + ", " + paisOrigen + ", " + casaProductora + ", " + idiomaOriginal
                + ", " + actores + '}';
    }
}
