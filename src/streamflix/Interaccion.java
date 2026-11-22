package streamflix;

import java.time.LocalDate;

/**
 * Interaccion entre un usuario y una pelicula.
 *
 * Guarda las llaves foraneas idUsuario e idPelicula, la calificacion, la
 * fecha y los nuevos campos pedidos: si se vio, cuantos minutos se vio,
 * si se guardo en favoritos y cuantas veces se vio la pelicula.
 *
 * Una calificacion 0 significa "sin calificacion" (por ejemplo, cuando el
 * usuario no vio la pelicula).
 */
public class Interaccion {
    private final int idInteraccion;
    private final int idUsuario;   // FK -> Usuario
    private final int idPelicula;  // FK -> Pelicula
    private int calificacion;
    private final LocalDate fecha;
    private boolean visto;
    private int minutosVistos;
    private boolean guardadoFavoritos;
    private int vecesVista;

    public Interaccion(int idInteraccion, int idUsuario, int idPelicula,
                       int calificacion, LocalDate fecha, boolean visto,
                       int minutosVistos, boolean guardadoFavoritos, int vecesVista) {
        if (idInteraccion <= 0) {
            throw new IllegalArgumentException("Id de interaccion invalido: " + idInteraccion);
        }
        if (idUsuario <= 0) {
            throw new IllegalArgumentException("FK id_usuario invalido: " + idUsuario);
        }
        if (idPelicula <= 0) {
            throw new IllegalArgumentException("FK id_pelicula invalido: " + idPelicula);
        }
        if (calificacion < 0 || calificacion > 5) {
            throw new IllegalArgumentException("Calificacion fuera de rango: " + calificacion);
        }
        if (minutosVistos < 0) {
            throw new IllegalArgumentException("Minutos vistos invalidos: " + minutosVistos);
        }
        if (vecesVista < 0) {
            throw new IllegalArgumentException("Veces vista invalido: " + vecesVista);
        }
        this.idInteraccion = idInteraccion;
        this.idUsuario = idUsuario;
        this.idPelicula = idPelicula;
        this.calificacion = calificacion;
        this.fecha = fecha;
        this.visto = visto;
        this.minutosVistos = minutosVistos;
        this.guardadoFavoritos = guardadoFavoritos;
        this.vecesVista = vecesVista;
    }

    public int getId() { return idInteraccion; }

    public int getIdInteraccion() { return idInteraccion; }

    public int getIdUsuario() { return idUsuario; }

    public int getIdPelicula() { return idPelicula; }

    public int getCalificacion() { return calificacion; }

    public void setCalificacion(int calificacion) {
        if (calificacion < 0 || calificacion > 5) {
            throw new IllegalArgumentException("Calificacion fuera de rango: " + calificacion);
        }
        this.calificacion = calificacion;
    }

    public LocalDate getFecha() { return fecha; }

    public boolean isVisto() { return visto; }

    public boolean getVisto() { return visto; }

    public int getMinutosVistos() { return minutosVistos; }

    public boolean isGuardadoFavoritos() { return guardadoFavoritos; }

    public boolean getGuardadoFavoritos() { return guardadoFavoritos; }

    public int getVecesVista() { return vecesVista; }

    /** Registra una vista y acumula los minutos reproducidos. */
    public void registrarVista(int minutos) {
        if (minutos < 0) {
            throw new IllegalArgumentException("Minutos invalidos: " + minutos);
        }
        this.visto = true;
        this.minutosVistos += minutos;
        this.vecesVista++;
    }

    /** Marca la pelicula como guardada en favoritos. */
    public void marcarFavorito() {
        this.guardadoFavoritos = true;
    }

    /** Suma una reproduccion mas de la pelicula. */
    public void sumarVista() {
        this.vecesVista++;
        this.visto = true;
    }

    /** Solo cuenta como positiva si la pelicula se vio y saco 4 o 5. */
    public boolean esPositiva() {
        return visto && calificacion >= 4;
    }

    @Override
    public String toString() {
        return "Interaccion{id=" + idInteraccion + ", usuario=" + idUsuario
                + ", pelicula=" + idPelicula + ", calificacion=" + calificacion
                + ", fecha=" + fecha + ", visto=" + visto
                + ", minutos=" + minutosVistos + ", favorito=" + guardadoFavoritos
                + ", veces=" + vecesVista + '}';
    }
}
