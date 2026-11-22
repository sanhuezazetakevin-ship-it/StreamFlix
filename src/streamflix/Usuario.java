package streamflix;

import java.util.Objects;

/**
 * Usuario guarda solo los datos fijos de la persona: id, edad y pais.
 *
 * Los generos, el idioma y el actor favoritos NO estan aqui. Se calculan
 * recorriendo las interacciones del usuario con el catalogo de peliculas y
 * viven en la clase {@link Preferencias}, como indico el profesor.
 *
 * El historial tampoco se duplica aqui: la unica fuente es
 * {@link RepositorioStreamFlix#interaccionesDeUsuario(int)}.
 */
public class Usuario {
    private final int idUsuario;
    private final int edad;
    private final String pais;
    private Preferencias preferencias;

    public Usuario(int idUsuario, int edad, String pais) {
        if (idUsuario <= 0) {
            throw new IllegalArgumentException("Id de usuario invalido: " + idUsuario);
        }
        if (edad < 0 || edad > 120) {
            throw new IllegalArgumentException("Edad invalida: " + edad);
        }
        this.idUsuario = idUsuario;
        this.edad = edad;
        this.pais = Objects.requireNonNull(pais, "El pais no puede ser null");
    }

    public int getId() { return idUsuario; }

    public int getIdUsuario() { return idUsuario; }

    public int getEdad() { return edad; }

    public String getPais() { return pais; }

    public Preferencias getPreferencias() { return preferencias; }

    public void setPreferencias(Preferencias preferencias) {
        this.preferencias = preferencias;
    }

    @Override
    public String toString() {
        return "Usuario{id_usuario=" + idUsuario + ", edad=" + edad + ", pais=" + pais + '}';
    }
}
