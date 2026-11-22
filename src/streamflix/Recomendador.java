package streamflix;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public class Recomendador {
    private final RepositorioStreamFlix repositorio;
    private final ArbolDecision arbol;
    private final Map<Integer, Double> promediosPelicula;

    public Recomendador(RepositorioStreamFlix repositorio) {
        this.repositorio = Objects.requireNonNull(repositorio, "El repositorio no puede ser null");
        this.arbol = new ArbolDecision(repositorio);
        this.promediosPelicula = new HashMap<>();
        // Se calcula una vez por pelicula; antes se hacia dentro del comparador del sorted.
        for (Pelicula pelicula : repositorio.getPeliculas()) {
            promediosPelicula.put(pelicula.getId(), promedioPelicula(pelicula));
        }
    }

    public ArbolDecision getArbol() {
        return arbol;
    }

    public List<Pelicula> recomendar(Usuario usuario, int limite) {
        Objects.requireNonNull(usuario, "El usuario no puede ser null");
        if (limite <= 0) {
            throw new IllegalArgumentException("El limite debe ser positivo: " + limite);
        }
        List<Pelicula> candidatas = repositorio.peliculasNoVistas(usuario.getId());
        Optional<Genero> favorito = repositorio.generoFavorito(usuario.getId());
        Optional<Genero> secundario = repositorio.generoSecundario(usuario.getId());

        List<Pelicula> recomendadas = candidatas.stream()
                .filter(pelicula -> arbol.recomendar(usuario, pelicula))
                .sorted((a, b) -> {
                    int prioridadA = prioridadGenero(favorito, secundario, a);
                    int prioridadB = prioridadGenero(favorito, secundario, b);
                    if (prioridadA != prioridadB) {
                        return Integer.compare(prioridadA, prioridadB);
                    }
                    return Double.compare(promediosPelicula.getOrDefault(b.getId(), 0.0),
                            promediosPelicula.getOrDefault(a.getId(), 0.0));
                })
                .limit(limite)
                .collect(Collectors.toList());

        if (!recomendadas.isEmpty()) {
            return recomendadas;
        }

        // Cold start: si el usuario no tiene historial, se usan las mas populares
        // que sean aptas para su edad.
        if (repositorio.interaccionesDeUsuario(usuario.getId()).isEmpty()) {
            return candidatas.stream()
                    .filter(pelicula -> pelicula.esAptaPara(usuario.getEdad()))
                    .sorted((a, b) -> Long.compare(
                            cantidadInteracciones(b), cantidadInteracciones(a)))
                    .limit(limite)
                    .collect(Collectors.toList());
        }

        return recomendadas;
    }

    private int prioridadGenero(Optional<Genero> favorito, Optional<Genero> secundario,
                                Pelicula pelicula) {
        if (favorito.map(genero -> genero == pelicula.getGenero()).orElse(false)) {
            return 0;
        }
        if (secundario.map(genero -> genero == pelicula.getGenero()).orElse(false)) {
            return 1;
        }
        return 2;
    }

    private double promedioPelicula(Pelicula pelicula) {
        return repositorio.interaccionesDePelicula(pelicula.getId()).stream()
                .mapToInt(Interaccion::getCalificacion)
                .filter(calificacion -> calificacion > 0) // 0 = sin calificacion
                .average()
                .orElse(0.0);
    }

    private long cantidadInteracciones(Pelicula pelicula) {
        return repositorio.interaccionesDePelicula(pelicula.getId()).size();
    }
}
