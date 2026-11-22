package streamflix;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Punto de entrada del programa.
 *
 * Carga los cuatro CSV desde la carpeta "data", valida las llaves foraneas,
 * recalcula las preferencias desde las interacciones y muestra recomendaciones.
 */
public class Main {
    public static void main(String[] args) {
        Path carpetaDatos = args.length > 0 ? Paths.get(args[0]) : Paths.get("data");
        RepositorioStreamFlix repositorio = new RepositorioStreamFlix();

        try {
            repositorio.cargarTodo(carpetaDatos);
            repositorio.validarLlavesForaneas();
        } catch (Exception e) {
            System.err.println("Error al cargar los CSV: " + e.getMessage());
            System.err.println();
            System.err.println(LectorCSV.encabezadosEsperados());
            return;
        }

        System.out.println("=== CARGA DE CSV ===");
        System.out.println("Usuarios cargados: " + repositorio.getUsuarios().size());
        System.out.println("Peliculas cargadas: " + repositorio.getPeliculas().size());
        System.out.println("Interacciones cargadas: " + repositorio.getInteracciones().size());
        System.out.println("Preferencias cargadas: " + repositorio.getPreferencias().size());
        System.out.println("Llaves foraneas: OK");

        Usuario usuario = repositorio.buscarUsuario(1)
                .orElseThrow(() -> new IllegalStateException("No existe el usuario 1"));
        Preferencias preferencias = usuario.getPreferencias();

        System.out.println("\n=== PREFERENCIAS CALCULADAS DESDE INTERACCIONES ===");
        System.out.println("Usuario: " + usuario);
        System.out.println("Genero favorito: " + preferencias.getGeneroFavorito());
        System.out.println("Genero secundario: " + preferencias.getGeneroSecundario());
        System.out.println("Idioma favorito: " + preferencias.getIdiomaFavorito());
        System.out.println("Actor favorito: " + preferencias.getActorFavorito());
        System.out.println("Fecha de calculo: " + preferencias.getFechaCalculo());
        System.out.println("Interacciones (recursivo): "
                + repositorio.contarInteraccionesRecursivo(usuario.getId()));

        Recomendador recomendador = new Recomendador(repositorio);
        List<Pelicula> recomendadas = recomendador.recomendar(usuario, 5);

        System.out.println("\nPeliculas recomendadas para el usuario "
                + usuario.getId() + ":");
        if (recomendadas.isEmpty()) {
            System.out.println("  (sin recomendaciones)");
        } else {
            for (Pelicula pelicula : recomendadas) {
                System.out.println("  - " + pelicula.getTitulo()
                        + " (" + pelicula.getGenero()
                        + ", " + pelicula.getAnio()
                        + ", " + pelicula.getClasificacion() + ")");
            }
        }

        System.out.println("\nArbol de decision:");
        recomendador.getArbol().imprimirArbol();
        System.out.println("\nNodos: " + recomendador.getArbol().contarNodos()
                + ", hojas: " + recomendador.getArbol().contarHojas());
    }
}
