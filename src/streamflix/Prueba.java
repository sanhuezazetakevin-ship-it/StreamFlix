package streamflix;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/** Casos de prueba sobre el dataset cargado desde los cuatro CSV. */
public class Prueba {
    public static void main(String[] args) throws Exception {
        Path carpeta = args.length > 0 ? Paths.get(args[0]) : Paths.get("data");
        RepositorioStreamFlix repo = new RepositorioStreamFlix();
        repo.cargarTodo(carpeta);
        repo.validarLlavesForaneas();
        ArbolDecision arbol = new ArbolDecision(repo);

        System.out.println("CSV -> " + repo.getUsuarios().size() + " usuarios, "
                + repo.getPeliculas().size() + " peliculas, "
                + repo.getInteracciones().size() + " interacciones, "
                + repo.getPreferencias().size() + " preferencias");
        System.out.println("FK: OK\n");

        Usuario sofia = repo.buscarUsuario(3).orElseThrow();
        System.out.println("Preferencias de Sofia: " + sofia.getPreferencias());
        System.out.println("Sofia P6 (90, G, animacion): "
                + arbol.recomendar(sofia, repo.buscarPelicula(6).orElseThrow()));
        System.out.println("Sofia P7 (110, PG, animacion): "
                + arbol.recomendar(sofia, repo.buscarPelicula(7).orElseThrow()));
        System.out.println("Sofia P18 (95, PG, comedia): "
                + arbol.recomendar(sofia, repo.buscarPelicula(18).orElseThrow()));
        System.out.println("Sofia P19 (95, PG-13, accion): "
                + arbol.recomendar(sofia, repo.buscarPelicula(19).orElseThrow()));

        Usuario luis = repo.buscarUsuario(2).orElseThrow();
        System.out.println("\nLuis P15 (R): "
                + arbol.recomendar(luis, repo.buscarPelicula(15).orElseThrow()));
        System.out.println("Luis P16 (PG-13, accion): "
                + arbol.recomendar(luis, repo.buscarPelicula(16).orElseThrow()));

        Usuario ana = repo.buscarUsuario(1).orElseThrow();
        System.out.println("\nAna P15 (R, 24 anos): "
                + arbol.recomendar(ana, repo.buscarPelicula(15).orElseThrow()));
        System.out.println("Ana P9 (terror): "
                + arbol.recomendar(ana, repo.buscarPelicula(9).orElseThrow()));

        Usuario carlos = repo.buscarUsuario(4).orElseThrow();
        Recomendador rec = new Recomendador(repo);
        List<Pelicula> cold = rec.recomendar(carlos, 3);
        System.out.println("\nCold start Carlos: " + cold.size());
        for (Pelicula p : cold) System.out.println("  " + p.getTitulo());
    }
}
