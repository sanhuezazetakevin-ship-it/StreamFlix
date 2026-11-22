package streamflix;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Guarda las cuatro entidades que se leen de los CSV:
 * Usuarios, Peliculas, Interacciones y Preferencias.
 *
 * Antes de terminar la carga valida las llaves foraneas:
 *   interacciones.id_usuario   -> usuarios.id_usuario
 *   interacciones.id_pelicula  -> peliculas.id_pelicula
 *   preferencias.id_usuario    -> usuarios.id_usuario
 */
public class RepositorioStreamFlix {
    private static final int MINIMO_INTERACCIONES_AFINIDAD = 2;

    private final Map<Integer, Usuario> usuarios = new LinkedHashMap<>();
    private final Map<Integer, Pelicula> peliculas = new LinkedHashMap<>();
    private final Map<Integer, Preferencias> preferencias = new LinkedHashMap<>();
    private final List<Interaccion> interacciones = new ArrayList<>();
    private final Set<Integer> idsInteracciones = new HashSet<>();
    private final Map<Integer, List<Interaccion>> interaccionesPorUsuario = new HashMap<>();
    private final Map<Integer, List<Interaccion>> interaccionesPorPelicula = new HashMap<>();

    /** Carga los cuatro CSV desde una carpeta y valida las llaves foraneas. */
    public void cargarTodo(Path carpeta) throws IOException {
        limpiar();
        LectorCSV lector = new LectorCSV();

        for (Usuario usuario : lector.cargarUsuarios(carpeta.resolve("usuarios.csv"))) {
            if (usuarios.putIfAbsent(usuario.getId(), usuario) != null) {
                throw new IOException("PK duplicada en usuarios: id_usuario=" + usuario.getId());
            }
        }

        for (Pelicula pelicula : lector.cargarPeliculas(carpeta.resolve("peliculas.csv"))) {
            if (peliculas.putIfAbsent(pelicula.getId(), pelicula) != null) {
                throw new IOException("PK duplicada en peliculas: id_pelicula=" + pelicula.getId());
            }
        }

        for (Interaccion interaccion : lector.cargarInteracciones(carpeta.resolve("interacciones.csv"))) {
            if (!idsInteracciones.add(interaccion.getId())) {
                throw new IOException("PK duplicada en interacciones: id_interaccion="
                        + interaccion.getId());
            }
            // Validacion de llaves foraneas antes de usar los objetos referenciados.
            if (!usuarios.containsKey(interaccion.getIdUsuario())) {
                throw new IOException("FK violada (interacciones.id_usuario="
                        + interaccion.getIdUsuario() + ") no existe en usuarios");
            }
            if (!peliculas.containsKey(interaccion.getIdPelicula())) {
                throw new IOException("FK violada (interacciones.id_pelicula="
                        + interaccion.getIdPelicula() + ") no existe en peliculas");
            }
            interacciones.add(interaccion);
            usuarios.get(interaccion.getIdUsuario()).agregarInteraccion(interaccion);
            interaccionesPorUsuario
                    .computeIfAbsent(interaccion.getIdUsuario(), clave -> new ArrayList<>())
                    .add(interaccion);
            interaccionesPorPelicula
                    .computeIfAbsent(interaccion.getIdPelicula(), clave -> new ArrayList<>())
                    .add(interaccion);
        }

        for (Preferencias preferencia : lector.cargarPreferencias(carpeta.resolve("preferencias.csv"))) {
            if (!usuarios.containsKey(preferencia.getIdUsuario())) {
                throw new IOException("FK violada (preferencias.id_usuario="
                        + preferencia.getIdUsuario() + ") no existe en usuarios");
            }
            if (preferencias.putIfAbsent(preferencia.getIdUsuario(), preferencia) != null) {
                throw new IOException("PK duplicada en preferencias: id_usuario="
                        + preferencia.getIdUsuario());
            }
        }

        validarLlavesForaneas();

        // Los favoritos se generan desde las interacciones + peliculas, como pidio el profesor.
        // El CSV guarda el resultado; aqui se recalcula para que nunca quede desactualizado.
        recalcularPreferencias();
    }

    /** Verifica que toda llave foranea apunte a un registro existente. */
    public void validarLlavesForaneas() throws IOException {
        for (Interaccion interaccion : interacciones) {
            if (!usuarios.containsKey(interaccion.getIdUsuario())) {
                throw new IOException("FK violada (interacciones.id_usuario=" + interaccion.getIdUsuario()
                        + ") no existe en usuarios");
            }
            if (!peliculas.containsKey(interaccion.getIdPelicula())) {
                throw new IOException("FK violada (interacciones.id_pelicula="
                        + interaccion.getIdPelicula() + ") no existe en peliculas");
            }
        }
        for (Preferencias preferencia : preferencias.values()) {
            if (!usuarios.containsKey(preferencia.getIdUsuario())) {
                throw new IOException("FK violada (preferencias.id_usuario="
                        + preferencia.getIdUsuario() + ") no existe en usuarios");
            }
        }
    }

    /** Reconstruye Preferencias recorriendo Interaccion y cruzando con Pelicula. */
    public void recalcularPreferencias() {
        for (Usuario usuario : usuarios.values()) {
            Preferencias preferencia = preferencias.computeIfAbsent(
                    usuario.getId(), Preferencias::new);
            preferencia.calcularDesde(interaccionesDeUsuario(usuario.getId()), peliculas);
            usuario.setPreferencias(preferencia);
        }
    }

    private void limpiar() {
        usuarios.clear();
        peliculas.clear();
        preferencias.clear();
        interacciones.clear();
        idsInteracciones.clear();
        interaccionesPorUsuario.clear();
        interaccionesPorPelicula.clear();
    }

    public Optional<Usuario> buscarUsuario(int idUsuario) {
        return Optional.ofNullable(usuarios.get(idUsuario));
    }

    public Optional<Pelicula> buscarPelicula(int idPelicula) {
        return Optional.ofNullable(peliculas.get(idPelicula));
    }

    public Optional<Preferencias> buscarPreferencias(int idUsuario) {
        return Optional.ofNullable(preferencias.get(idUsuario));
    }

    public List<Interaccion> interaccionesDeUsuario(int idUsuario) {
        return Collections.unmodifiableList(
                interaccionesPorUsuario.getOrDefault(idUsuario, Collections.emptyList()));
    }

    public List<Interaccion> interaccionesDePelicula(int idPelicula) {
        return Collections.unmodifiableList(
                interaccionesPorPelicula.getOrDefault(idPelicula, Collections.emptyList()));
    }

    /** Solo descarta las peliculas que el usuario vio realmente. */
    public List<Pelicula> peliculasNoVistas(int idUsuario) {
        Set<Integer> vistas = interaccionesDeUsuario(idUsuario).stream()
                .filter(Interaccion::isVisto)
                .map(Interaccion::getIdPelicula)
                .collect(Collectors.toSet());

        return peliculas.values().stream()
                .filter(pelicula -> !vistas.contains(pelicula.getId()))
                .collect(Collectors.toList());
    }

    public Optional<Genero> generoFavorito(int idUsuario) {
        Preferencias preferencia = preferencias.get(idUsuario);
        if (preferencia == null || preferencia.getGeneroFavorito() == null) return Optional.empty();
        return Optional.of(preferencia.getGeneroFavorito());
    }

    public Optional<Genero> generoSecundario(int idUsuario) {
        Preferencias preferencia = preferencias.get(idUsuario);
        if (preferencia == null || preferencia.getGeneroSecundario() == null) return Optional.empty();
        return Optional.of(preferencia.getGeneroSecundario());
    }

    /** Epoca favorita del usuario: peliculas VISTAS con al menos dos notas de 4 o 5. */
    public Optional<Epoca> epocaFavorita(int idUsuario) {
        Map<Epoca, List<Integer>> calificacionesPorEpoca = new EnumMap<>(Epoca.class);
        for (Interaccion interaccion : interaccionesDeUsuario(idUsuario)) {
            if (!interaccion.esPositiva()) continue; // 0, 1, 2, 3 o "no visto" no son favorito
            Pelicula pelicula = peliculas.get(interaccion.getIdPelicula());
            if (pelicula != null) {
                calificacionesPorEpoca
                        .computeIfAbsent(pelicula.getEpoca(), epoca -> new ArrayList<>())
                        .add(interaccion.getCalificacion());
            }
        }
        return primerGrupoFavorito(calificacionesPorEpoca);
    }

    /** Pais favorito del usuario: peliculas VISTAS con al menos dos notas de 4 o 5. */
    public Optional<String> paisFavorito(int idUsuario) {
        Map<String, List<Integer>> calificacionesPorPais = new HashMap<>();
        for (Interaccion interaccion : interaccionesDeUsuario(idUsuario)) {
            if (!interaccion.esPositiva()) continue; // coherente con promedioPorEpoca() y Preferencias
            Pelicula pelicula = peliculas.get(interaccion.getIdPelicula());
            if (pelicula != null) {
                calificacionesPorPais
                        .computeIfAbsent(pelicula.getPaisOrigen(), pais -> new ArrayList<>())
                        .add(interaccion.getCalificacion());
            }
        }
        return primerGrupoFavorito(calificacionesPorPais);
    }

    private <T> Optional<T> primerGrupoFavorito(Map<T, List<Integer>> grupos) {
        List<T> ordenados = gruposOrdenados(grupos);
        return ordenados.isEmpty() ? Optional.empty() : Optional.of(ordenados.get(0));
    }

    /** Exige al menos dos positivas y ordena por cantidad, promedio y total. */
    private <T> List<T> gruposOrdenados(Map<T, List<Integer>> grupos) {
        return grupos.entrySet().stream()
                .filter(entrada -> entrada.getValue().stream()
                        .filter(calificacion -> calificacion >= 4)
                        .count() >= MINIMO_INTERACCIONES_AFINIDAD)
                .sorted((a, b) -> {
                    long positivasA = a.getValue().stream().filter(c -> c >= 4).count();
                    long positivasB = b.getValue().stream().filter(c -> c >= 4).count();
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

                    // Empate total: orden alfabetico para que el resultado no dependa
                    // del orden interno del HashMap.
                    return String.valueOf(a.getKey()).compareToIgnoreCase(String.valueOf(b.getKey()));
                })
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    public OptionalDouble promedioPorEpoca(int idUsuario, Epoca epoca) {
        return interaccionesDeUsuario(idUsuario).stream()
                .filter(Interaccion::esPositiva)
                .filter(interaccion -> {
                    Pelicula pelicula = peliculas.get(interaccion.getIdPelicula());
                    return pelicula != null && pelicula.getEpoca() == epoca;
                })
                .mapToInt(Interaccion::getCalificacion)
                .average();
    }

    public OptionalDouble promedioPorCasa(int idUsuario, String casaProductora) {
        return interaccionesDeUsuario(idUsuario).stream()
                .filter(Interaccion::esPositiva)
                .filter(interaccion -> {
                    Pelicula pelicula = peliculas.get(interaccion.getIdPelicula());
                    return pelicula != null
                            && pelicula.getCasaProductora().equalsIgnoreCase(casaProductora);
                })
                .mapToInt(Interaccion::getCalificacion)
                .average();
    }

    public boolean tieneAfinidadEpoca(int idUsuario, Epoca epoca) {
        long cantidad = interaccionesDeUsuario(idUsuario).stream()
                .filter(Interaccion::esPositiva)
                .filter(interaccion -> {
                    Pelicula pelicula = peliculas.get(interaccion.getIdPelicula());
                    return pelicula != null && pelicula.getEpoca() == epoca;
                })
                .count();
        OptionalDouble promedio = promedioPorEpoca(idUsuario, epoca);
        return cantidad >= MINIMO_INTERACCIONES_AFINIDAD
                && promedio.isPresent()
                && promedio.getAsDouble() >= 4.0;
    }

    public boolean tieneAfinidadCasa(int idUsuario, String casaProductora) {
        long cantidad = interaccionesDeUsuario(idUsuario).stream()
                .filter(Interaccion::esPositiva)
                .filter(interaccion -> {
                    Pelicula pelicula = peliculas.get(interaccion.getIdPelicula());
                    return pelicula != null
                            && pelicula.getCasaProductora().equalsIgnoreCase(casaProductora);
                })
                .count();
        OptionalDouble promedio = promedioPorCasa(idUsuario, casaProductora);
        return cantidad >= MINIMO_INTERACCIONES_AFINIDAD
                && promedio.isPresent()
                && promedio.getAsDouble() >= 4.0;
    }

    public int contarInteraccionesRecursivo(int idUsuario) {
        return contarInteraccionesRecursivo(interaccionesDeUsuario(idUsuario), 0);
    }

    private int contarInteraccionesRecursivo(List<Interaccion> lista, int indice) {
        if (indice >= lista.size()) return 0;
        return 1 + contarInteraccionesRecursivo(lista, indice + 1);
    }

    public int contarPeliculasDeUnGenero(Genero genero) {
        return contarPeliculasDeUnGenero(new ArrayList<>(peliculas.values()), genero, 0);
    }

    private int contarPeliculasDeUnGenero(List<Pelicula> lista, Genero genero, int indice) {
        if (indice >= lista.size()) return 0;
        int coincide = lista.get(indice).getGenero() == genero ? 1 : 0;
        return coincide + contarPeliculasDeUnGenero(lista, genero, indice + 1);
    }

    public Collection<Usuario> getUsuarios() {
        return Collections.unmodifiableCollection(usuarios.values());
    }

    public Collection<Pelicula> getPeliculas() {
        return Collections.unmodifiableCollection(peliculas.values());
    }

    public Collection<Preferencias> getPreferencias() {
        return Collections.unmodifiableCollection(preferencias.values());
    }

    public List<Interaccion> getInteracciones() {
        return Collections.unmodifiableList(interacciones);
    }
}
