package streamflix;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import weka.classifiers.evaluation.Evaluation;
import weka.classifiers.trees.J48;
import weka.core.Instance;
import weka.core.Instances;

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
        verificar("39 peliculas", true, repo.getPeliculas().size() == 39);
        verificar("1000 interacciones", true, repo.getInteracciones().size() == 1000);
        verificar("8 preferencias", true, repo.getPreferencias().size() == 8);

        Usuario sofia = repo.buscarUsuario(3).orElseThrow();
        verificar("Genero favorito de Sofia = ANIMACION", true,
                sofia.getPreferencias().getGeneroFavorito() == Genero.ANIMACION);
        verificar("Sofia P6 (92, G, animacion)", true,
                arbol.recomendar(sofia, repo.buscarPelicula(6).orElseThrow()));
        verificar("Sofia P7 (115, PG, animacion)", false,
                arbol.recomendar(sofia, repo.buscarPelicula(7).orElseThrow()));
        verificar("Sofia P18 (98, PG, comedia)", true,
                arbol.recomendar(sofia, repo.buscarPelicula(18).orElseThrow()));
        verificar("Sofia P19 (125, PG-13, accion)", false,
                arbol.recomendar(sofia, repo.buscarPelicula(19).orElseThrow()));

        Usuario luis = repo.buscarUsuario(2).orElseThrow();
        verificar("Luis P15 (R)", false,
                arbol.recomendar(luis, repo.buscarPelicula(15).orElseThrow()));
        verificar("Luis P16 (PG-13, accion)", true,
                arbol.recomendar(luis, repo.buscarPelicula(16).orElseThrow()));

        Usuario ana = repo.buscarUsuario(1).orElseThrow();
        verificar("Ana P15 (R, 24 anos, genero favorito)", true,
                arbol.recomendar(ana, repo.buscarPelicula(15).orElseThrow()));
        verificar("Ana P9 (terror)", false,
                arbol.recomendar(ana, repo.buscarPelicula(9).orElseThrow()));

        Usuario carlos = repo.buscarUsuario(4).orElseThrow();
        Recomendador rec = new Recomendador(repo);
        List<Pelicula> cold = rec.recomendar(carlos, 3);
        verificar("Cold start Carlos: 3 recomendaciones", true, cold.size() == 3);
        verificar("Cold start 1 = The Polar Express", true,
                "The Polar Express".equals(cold.get(0).getTitulo()));
        verificar("Cold start 2 = Toy Story", true,
                "Toy Story".equals(cold.get(1).getTitulo()));
        verificar("Cold start 3 = Toy Story 3", true,
                "Toy Story 3".equals(cold.get(2).getTitulo()));

        System.out.println("\n=== ARBOL MANUAL: EVALUACION LEAVE ONE OUT ===");
        ArbolDecision.Metricas loo = arbol.evaluarLeaveOneOut();
        System.out.println("  VP=" + loo.getVerdaderosPositivos()
                + " FP=" + loo.getFalsosPositivos()
                + " FN=" + loo.getFalsosNegativos()
                + " VN=" + loo.getVerdaderosNegativos());
        System.out.println("  " + loo);
        verificar("LOO evaluo las 1000 interacciones", true, loo.getTotal() == 1000);
        verificar("LOO accuracy 0.7310 (catalogo real)", true,
                Math.abs(loo.accuracy() - 0.7310) < 1e-9);
        verificar("LOO F1 0.7135 (catalogo real)", true,
                Math.abs(loo.f1() - 0.7135) < 1e-4);

        System.out.println("\n=== J48 CON WEKA: VERIFICACION ===");
        Set<Integer> idsEntrenamiento = new TreeSet<>();
        for (int id = 1; id <= 800; id++) idsEntrenamiento.add(id);
        PracticaJ48.Division division = PracticaJ48.dividir(
                PracticaJ48.crearInteracciones(carpeta, idsEntrenamiento));
        Instances tren = PracticaJ48.crearInstances(division.entrenamiento);
        Instances prueba = PracticaJ48.crearInstances(division.prueba);

        verificar("J48: 800 filas de entrenamiento", true,
                division.entrenamiento.size() == 800);
        verificar("J48: 200 filas de prueba", true, division.prueba.size() == 200);
        verificar("J48: 6 atributos Weka", true, tren.numAttributes() == 6);
        verificar("J48: clase resultado", true,
                "resultado".equals(tren.classAttribute().name()));
        verificar("J48: edad numerica", true, tren.attribute("edad").isNumeric());
        verificar("J48: duracion numerica", true, tren.attribute("duracion").isNumeric());
        verificar("J48: genero nominal", true,
                tren.attribute("genero_pelicula").isNominal());

        J48 j48 = new J48();
        j48.setUnpruned(false);
        j48.setMinNumObj(1);
        j48.setConfidenceFactor(0.25f);
        j48.buildClassifier(tren);
        verificar("J48: 5 nodos", true, (int) j48.measureTreeSize() == 5);
        verificar("J48: 3 hojas", true, (int) j48.measureNumLeaves() == 3);

        Evaluation evaluacion = new Evaluation(tren);
        evaluacion.evaluateModel(j48, prueba);
        verificar("J48: 161/200 en prueba", true, (int) evaluacion.correct() == 161);
        verificar("J48: accuracy 0.8050", true,
                Math.abs(evaluacion.pctCorrect() / 100.0 - 0.8050) < 1e-9);

        Map<String, String> caso = new LinkedHashMap<>();
        caso.put("edad", "24");
        caso.put("genero_pelicula", "ACCION");
        caso.put("duracion", "95");
        caso.put("coincide_genero", "SI");
        caso.put("actor_favorito_presente", "SI");
        Instance nuevo = PracticaJ48.crearCasoNuevo(tren, caso);
        String prediccion = tren.classAttribute().value((int) j48.classifyInstance(nuevo));
        verificar("J48: caso nuevo Recomendar", true, "Recomendar".equals(prediccion));

        System.out.println("\n" + (fallos == 0
                ? "Todas las verificaciones pasaron"
                : fallos + " verificaciones fallaron"));
        if (fallos > 0) System.exit(1);
    }
}
