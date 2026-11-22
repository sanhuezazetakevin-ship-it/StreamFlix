package streamflix;

@FunctionalInterface
public interface Condicion {
    boolean evaluar(Usuario usuario, Pelicula pelicula, RepositorioStreamFlix repositorio);
}
