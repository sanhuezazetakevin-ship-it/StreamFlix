package streamflix;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/** Casos de prueba sobre el dataset cargado desde los cuatro CSV. */
public class Prueba {
    static int fallos = 0;

    static void verificar(String caso, boolean esperado, boolean real) {
        System.out.println((esperado == real ? "OK    " : "FALLA ") + caso);
        if (esperado != real) fallos++;
    }

    public static void main(String[] args) throws Exception {
        Path carpeta = args.length > 0 ? Paths.get(args[0]) : Paths.get("data");
        RepositorioStreamFlix repo = new RepositorioStreamFlix();
        repo.cargarTodo(carpeta);
        ArbolDecision arbol = new ArbolDecision(repo);

        System.out.println("CSV -> " + repo.getUsuarios().size() + " usuarios, "
                + repo.getPeliculas().size() + " peliculas, "
                + repo.getInteracciones().size() + " interacciones, "
                + repo.getPreferencias().size() + " preferencias");
        verificar("8 usuarios", true, repo.getUsuarios().size() == 8);
        verificar("19 peliculas", true, repo.getPeliculas().size() == 19);
        verificar("1000 interacciones", true, repo.getInteracciones().size() == 1000);
        verificar("8 preferencias", true, repo.getPreferencias().size() == 8);

        Usuario sofia = repo.buscarUsuario(3).orElseThrow();
        verificar("Genero favorito de Sofia = ANIMACION", true,
                sofia.getPreferencias().getGeneroFavorito() == Genero.ANIMACION);
        verificar("Sofia P6 (90, G, animacion)", true,
                arbol.recomendar(sofia, repo.buscarPelicula(6).orElseThrow()));
        verificar("Sofia P7 (110, PG, animacion)", false,
                arbol.recomendar(sofia, repo.buscarPelicula(7).orElseThrow()));
        verificar("Sofia P18 (95, PG, comedia)", true,
                arbol.recomendar(sofia, repo.buscarPelicula(18).orElseThrow()));
        verificar("Sofia P19 (95, PG-13, accion)", false,
                arbol.recomendar(sofia, repo.buscarPelicula(19).orElseThrow()));

        Usuario luis = repo.buscarUsuario(2).orElseThrow();
        verificar("Luis P15 (R)", false,
                arbol.recomendar(luis, repo.buscarPelicula(15).orElseThrow()));
        verificar("Luis P16 (PG-13, accion)", true,
                arbol.recomendar(luis, repo.buscarPelicula(16).orElseThrow()));

        Usuario ana = repo.buscarUsuario(1).orElseThrow();
        verificar("Ana P15 (R, 24 anos)", false,
                arbol.recomendar(ana, repo.buscarPelicula(15).orElseThrow()));
        verificar("Ana P9 (terror)", false,
                arbol.recomendar(ana, repo.buscarPelicula(9).orElseThrow()));

        Usuario carlos = repo.buscarUsuario(4).orElseThrow();
        Recomendador rec = new Recomendador(repo);
        List<Pelicula> cold = rec.recomendar(carlos, 3);
        verificar("Cold start Carlos: 3 recomendaciones", true, cold.size() == 3);
        verificar("Cold start 1 = El libro magico", true,
                "El libro magico".equals(cold.get(0).getTitulo()));
        verificar("Cold start 2 = El bosque de colores", true,
                "El bosque de colores".equals(cold.get(1).getTitulo()));
        verificar("Cold start 3 = Suenos de papel", true,
                "Suenos de papel".equals(cold.get(2).getTitulo()));

        System.out.println("\n=== ARBOL MANUAL: EVALUACION LEAVE ONE OUT ===");
        ArbolDecision.Metricas loo = arbol.evaluarLeaveOneOut();
        System.out.println("  VP=" + loo.getVerdaderosPositivos()
                + " FP=" + loo.getFalsosPositivos()
                + " FN=" + loo.getFalsosNegativos()
                + " VN=" + loo.getVerdaderosNegativos());
        System.out.println("  " + loo);
        verificar("LOO evaluo las 1000 interacciones", true, loo.getTotal() == 1000);
        verificar("LOO accuracy > 0.75 (meta del avance 1)", true, loo.accuracy() > 0.75);
        verificar("LOO F1 > 0.65 (meta del avance 1)", true, loo.f1() > 0.65);

        System.out.println("\n" + (fallos == 0
                ? "Todas las verificaciones pasaron"
                : fallos + " verificaciones fallaron"));
        if (fallos > 0) System.exit(1);
    }
}
