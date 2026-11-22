package streamflix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Usuario guarda solo los datos fijos de la persona: id, edad y pais.
 *
 * Los generos, el idioma y el actor favoritos NO estan aqui. Se calculan
 * recorriendo las interacciones del usuario con el catalogo de peliculas y
 * viven en la clase {@link Preferencias}, como indico el profesor.
 */
public class Usuario {
    private final int idUsuario;
    private final int edad;
    private final String pais;
    private final List<Interaccion> historial = new ArrayList<>();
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

    public boolean esMenorDe(int limite) {
        return edad < limite;
    }

    public void agregarInteraccion(Interaccion interaccion) {
        historial.add(Objects.requireNonNull(interaccion, "La interaccion no puede ser null"));
    }

    public List<Interaccion> getHistorial() {
        return Collections.unmodifiableList(historial);
    }

    public Preferencias getPreferencias() { return preferencias; }

    public void setPreferencias(Preferencias preferencias) {
        this.preferencias = preferencias;
    }

    @Override
    public String toString() {
        return "Usuario{id_usuario=" + idUsuario + ", edad=" + edad + ", pais=" + pais + '}';
    }
}
