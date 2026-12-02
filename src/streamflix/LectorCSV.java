package streamflix;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Lee los cuatro archivos CSV del proyecto.
 *
 * Formato: UTF-8, separador ';' y primera fila de encabezados.
 * Si no existen en data/, se generan desde los datos de ejemplo
 * incorporados aqui: la entrega no incluye archivos .csv.
 * Los actores de una pelicula se separan con '|' dentro de su columna.
 * Cada metodo valida la cantidad de campos y convierte los datos a objetos.
 */
public class LectorCSV {
    private static final String SEPARADOR = ";";
    private static final String SEPARADOR_ACTORES = "\\|";

    private static final String[] CABECERA_USUARIOS = {
        "id_usuario", "edad", "pais"
    };
    private static final String[] CABECERA_PELICULAS = {
        "id_pelicula", "titulo", "genero", "duracion_min", "clasificacion",
        "anio", "pais_origen", "casa_productora", "idioma_original", "actores"
    };
    private static final String[] CABECERA_INTERACCIONES = {
        "id_interaccion", "id_usuario", "id_pelicula", "calificacion", "fecha",
        "visto", "minutos_vistos", "guardado_favoritos", "veces_vista"
    };
    private static final String[] CABECERA_PREFERENCIAS = {
        "id_usuario", "genero_favorito", "genero_secundario",
        "idioma_favorito", "actor_favorito", "fecha_calculo"
    };


    /* Datos de ejemplo: mismos archivos que antes estaban en data/. */
    private static final String DATOS_USUARIOS =
            String.join("\n", new String[] {
            "id_usuario;edad;pais",
            "1;24;Peru",
            "2;15;Mexico",
            "3;10;Peru",
            "4;40;Chile",
            "5;17;Argentina",
            "6;28;Colombia",
            "7;22;Chile",
            "8;35;Peru"
            }) + "\n";

    private static final String DATOS_PELICULAS =
            String.join("\n", new String[] {
            "id_pelicula;titulo;genero;duracion_min;clasificacion;anio;pais_origen;casa_productora;idioma_original;actores",
            "1;Toy Story;ANIMACION;81;G;1995;EE.UU.;Pixar/Disney;Ingles;Tom Hanks|Tim Allen",
            "2;Big;COMEDIA_FAMILIAR;104;PG;1988;EE.UU.;20th Century Fox;Ingles;Tom Hanks|Elizabeth Perkins",
            "3;Jumanji: Welcome to the Jungle;ACCION;119;PG-13;2017;EE.UU.;Sony Pictures;Ingles;Dwayne Johnson|Kevin Hart",
            "4;The Devil Wears Prada;DRAMA;109;PG-13;2006;EE.UU.;20th Century Fox;Ingles;Anne Hathaway|Meryl Streep",
            "5;The Pacifier;COMEDIA_FAMILIAR;95;PG;2005;EE.UU.;Walt Disney;Ingles;Vin Diesel|Faith Ford",
            "6;Toy Story 2;ANIMACION;92;G;1999;EE.UU.;Pixar/Disney;Ingles;Tom Hanks|Tim Allen",
            "7;The Incredibles;ANIMACION;115;PG;2004;EE.UU.;Pixar/Disney;Ingles;Craig T. Nelson|Samuel L. Jackson",
            "8;San Andreas;ACCION;114;PG-13;2015;EE.UU.;Warner Bros.;Ingles;Dwayne Johnson|Carla Gugino",
            "9;The Conjuring;TERROR;112;R;2013;EE.UU.;Warner Bros.;Ingles;Vera Farmiga|Patrick Wilson",
            "10;Arrival;CIENCIA_FICCION;116;PG-13;2016;EE.UU.;Paramount;Ingles;Amy Adams|Jeremy Renner",
            "11;The Revenant;DRAMA;156;R;2015;EE.UU.;20th Century Fox;Ingles;Leonardo DiCaprio|Tom Hardy",
            "12;The Goonies;AVENTURA;114;PG;1985;EE.UU.;Warner Bros.;Ingles;Sean Astin|Josh Brolin",
            "13;Toy Story 3;ANIMACION;103;G;2010;EE.UU.;Pixar/Disney;Ingles;Tom Hanks|Tim Allen",
            "14;Toy Story 4;ANIMACION;100;G;2019;EE.UU.;Pixar/Disney;Ingles;Tom Hanks|Tim Allen",
            "15;Max Payne;ACCION;100;R;2008;EE.UU.;20th Century Fox;Ingles;Dwayne Johnson|Mark Wahlberg",
            "16;Fast & Furious;ACCION;107;PG-13;2009;EE.UU.;Universal;Ingles;Dwayne Johnson|Vin Diesel",
            "17;The Polar Express;ANIMACION;100;G;2004;EE.UU.;Warner Bros.;Ingles;Tom Hanks|Daryl Sabara",
            "18;Cheaper by the Dozen;COMEDIA_FAMILIAR;98;PG;2003;EE.UU.;20th Century Fox;Ingles;Steve Martin|Bonnie Hunt",
            "19;Black Adam;ACCION;125;PG-13;2022;EE.UU.;Warner Bros.;Ingles;Dwayne Johnson|Henry Cavill",
            "20;Finding Nemo;ANIMACION;100;G;2003;EE.UU.;Pixar/Disney;Ingles;Albert Brooks|Ellen DeGeneres",
            "21;Shrek;ANIMACION;90;PG;2001;EE.UU.;DreamWorks;Ingles;Mike Myers|Eddie Murphy",
            "22;Coco;ANIMACION;105;PG;2017;EE.UU.;Pixar/Disney;Ingles;Anthony Gonzalez|Gael Garcia Bernal",
            "23;Spider-Man: Into the Spider-Verse;ANIMACION;117;PG;2018;EE.UU.;Sony Pictures;Ingles;Shameik Moore|Jake Johnson",
            "24;John Wick;ACCION;101;R;2014;EE.UU.;Lionsgate;Ingles;Keanu Reeves|Michael Nyqvist",
            "25;Mad Max: Fury Road;ACCION;120;R;2015;Australia;Warner Bros.;Ingles;Tom Hardy|Charlize Theron",
            "26;Top Gun: Maverick;ACCION;130;PG-13;2022;EE.UU.;Paramount;Ingles;Tom Cruise|Miles Teller",
            "27;Gladiator;ACCION;155;R;2000;EE.UU.;DreamWorks;Ingles;Russell Crowe|Joaquin Phoenix",
            "28;Home Alone;COMEDIA_FAMILIAR;103;PG;1990;EE.UU.;20th Century Fox;Ingles;Macaulay Culkin|Joe Pesci",
            "29;Night at the Museum;COMEDIA_FAMILIAR;108;PG;2006;EE.UU.;20th Century Fox;Ingles;Ben Stiller|Robin Williams",
            "30;Paddington in Peru;COMEDIA_FAMILIAR;106;PG;2024;Reino Unido;StudioCanal;Ingles;Ben Whishaw|Hugh Bonneville",
            "31;Forrest Gump;DRAMA;142;PG-13;1994;EE.UU.;Paramount;Ingles;Tom Hanks|Robin Wright",
            "32;The Shawshank Redemption;DRAMA;142;R;1994;EE.UU.;Columbia Pictures;Ingles;Tim Robbins|Morgan Freeman",
            "33;Parasite;DRAMA;132;R;2019;Corea del Sur;CJ Entertainment;Coreano;Song Kang-ho|Lee Sun-kyun",
            "34;A Quiet Place;TERROR;90;PG-13;2018;EE.UU.;Paramount;Ingles;Emily Blunt|John Krasinski",
            "35;Get Out;TERROR;104;R;2017;EE.UU.;Universal;Ingles;Daniel Kaluuya|Allison Williams",
            "36;Interstellar;CIENCIA_FICCION;169;PG-13;2014;EE.UU.;Paramount;Ingles;Matthew McConaughey|Anne Hathaway",
            "37;Inception;CIENCIA_FICCION;148;PG-13;2010;EE.UU.;Warner Bros.;Ingles;Leonardo DiCaprio|Joseph Gordon-Levitt",
            "38;The Matrix;CIENCIA_FICCION;136;R;1999;EE.UU.;Warner Bros.;Ingles;Keanu Reeves|Laurence Fishburne",
            "39;Jurassic Park;AVENTURA;127;PG-13;1993;EE.UU.;Universal;Ingles;Sam Neill|Laura Dern"
            }) + "\n";

    private static final int TOTAL_INTERACCIONES = 1000;

    /* El usuario 4 se deja sin interacciones a proposito: asi se prueba cold start.
       El usuario 1 conserva solamente sus 5 interacciones originales. */
    private static final int[] USUARIOS_CON_HISTORIAL = {2, 3, 5, 6, 7, 8};

    /* Las positivas nuevas respetan el genero y el actor favorito que ya tenia
       cada usuario, para que recalcular Preferencias no cambie los documentos. */
    private static final int[] PELICULAS_POSITIVAS_ACCION = {3, 8, 15, 16, 19};
    private static final int[] PELICULAS_POSITIVAS_ANIMACION = {1, 6, 13, 14, 17};
    private static final int[] DURACIONES = {
        81, 104, 119, 109, 95, 92, 115, 114, 112, 116,
        156, 114, 103, 100, 100, 107, 100, 98, 125,
        100, 90, 105, 117, 101, 120, 130, 155, 103, 108,
        106, 142, 142, 132, 90, 104, 169, 148, 136, 127
    };

    /** Las 28 interacciones originales se conservan comoprimera parte del CSV. */
    private static final String DATOS_INTERACCIONES_BASE =
            String.join("\n", new String[] {
            "id_interaccion;id_usuario;id_pelicula;calificacion;fecha;visto;minutos_vistos;guardado_favoritos;veces_vista",
            "1;1;1;5;2026-01-10;SI;81;SI;2",
            "2;1;2;4;2026-01-12;SI;104;NO;1",
            "3;1;3;5;2026-01-15;SI;119;SI;1",
            "4;1;4;3;2026-01-18;SI;109;NO;1",
            "5;1;5;3;2026-01-20;SI;95;NO;1",
            "6;2;3;5;2026-02-01;SI;119;SI;3",
            "7;2;8;4;2026-02-03;SI;114;NO;1",
            "8;2;6;4;2026-02-05;SI;92;NO;1",
            "9;3;1;5;2026-02-10;SI;81;SI;1",
            "10;3;2;4;2026-02-12;SI;104;NO;1",
            "11;3;5;;2026-02-14;NO;0;NO;0",
            "12;5;15;5;2026-03-01;SI;100;SI;2",
            "13;5;8;4;2026-03-03;SI;114;NO;1",
            "14;5;11;4;2026-03-05;SI;156;NO;1",
            "15;6;13;5;2026-01-05;SI;103;SI;2",
            "16;6;14;4;2026-01-07;SI;100;NO;1",
            "17;6;16;5;2026-01-09;SI;107;SI;1",
            "18;6;19;4;2026-01-11;SI;125;NO;1",
            "19;6;6;4;2026-01-13;SI;92;NO;1",
            "20;7;13;4;2026-02-15;SI;103;NO;1",
            "21;7;14;5;2026-02-17;SI;100;SI;1",
            "22;7;16;4;2026-02-19;SI;107;NO;1",
            "23;7;9;2;2026-02-21;SI;40;NO;1",
            "24;8;13;5;2026-03-10;SI;103;SI;2",
            "25;8;14;4;2026-03-12;SI;100;NO;1",
            "26;8;16;5;2026-03-14;SI;107;SI;1",
            "27;8;19;3;2026-03-16;SI;125;NO;1",
            "28;8;6;5;2026-03-18;SI;92;NO;1"
            }) + "\n";

    /**
     * Devuelve el CSV completo de interacciones: las 28 filas historicas mas
     * las necesarias hasta llegar a 1000. La generacion es determinista
     * (misma semilla = mismo archivo) y no depende de la hora del sistema.
     */
    private static String datosInteracciones() {
        StringBuilder texto = new StringBuilder(DATOS_INTERACCIONES_BASE);
        Random aleatorio = new Random(20260320L);

        for (int id = 29; id <= TOTAL_INTERACCIONES; id++) {
            int idUsuario = USUARIOS_CON_HISTORIAL[aleatorio.nextInt(USUARIOS_CON_HISTORIAL.length)];
            int tipo = aleatorio.nextInt(10);
            int calificacion;
            int idPelicula;

            if (tipo < 4) {              // 40% positivas, coherentes con el perfil
                calificacion = aleatorio.nextBoolean() ? 5 : 4;
                int[] pozos = (idUsuario == 2 || idUsuario == 5)
                        ? PELICULAS_POSITIVAS_ACCION
                        : PELICULAS_POSITIVAS_ANIMACION;
                idPelicula = pozos[aleatorio.nextInt(pozos.length)];
            } else if (tipo < 9) {       // 50% vistas pero no favoritas
                calificacion = 1 + aleatorio.nextInt(3);
                idPelicula = 1 + aleatorio.nextInt(19);
            } else {                     // 10% sin calificacion (no vista)
                calificacion = 0;
                idPelicula = 1 + aleatorio.nextInt(19);
            }

            int dia = 1 + ((id * 7 + aleatorio.nextInt(5)) % 90);
            String fecha = LocalDate.of(2026, 1, 1).plusDays(dia - 1).toString();
            boolean visto = calificacion > 0;
            int minutos = visto ? DURACIONES[idPelicula - 1] : 0;
            String guardado = calificacion == 5 ? "SI" : "NO";

            texto.append(id).append(';').append(idUsuario).append(';').append(idPelicula)
                 .append(';').append(calificacion == 0 ? "" : String.valueOf(calificacion))
                 .append(';').append(fecha)
                 .append(';').append(visto ? "SI" : "NO")
                 .append(';').append(minutos)
                 .append(';').append(guardado)
                 .append(';').append(visto ? 1 : 0)
                 .append('\n');
        }
        return texto.toString();
    }

    private static final String DATOS_PREFERENCIAS =
            String.join("\n", new String[] {
            "id_usuario;genero_favorito;genero_secundario;idioma_favorito;actor_favorito;fecha_calculo",
            "1;ACCION;ANIMACION;Ingles;Tom Hanks;2026-03-20",
            "2;ACCION;ANIMACION;Ingles;Dwayne Johnson;2026-03-20",
            "3;ANIMACION;COMEDIA_FAMILIAR;Ingles;Tom Hanks;2026-03-20",
            "4;(sin definir);(sin definir);(sin definir);(sin definir);2026-03-20",
            "5;ACCION;DRAMA;Ingles;Dwayne Johnson;2026-03-20",
            "6;ANIMACION;ACCION;Ingles;Tom Hanks;2026-03-20",
            "7;ANIMACION;ACCION;Ingles;Tom Hanks;2026-03-20",
            "8;ANIMACION;ACCION;Ingles;Tom Hanks;2026-03-20"
            }) + "\n";

    public List<Usuario> cargarUsuarios(Path archivo) throws IOException {
        List<Usuario> usuarios = new ArrayList<>();
        try (BufferedReader lector = abrir(archivo)) {
            validarCabecera(lector, "usuarios.csv", CABECERA_USUARIOS);
            String linea;
            int numeroLinea = 1;
            while ((linea = lector.readLine()) != null) {
                numeroLinea++;
                if (linea.trim().isEmpty()) continue;
                String[] campos = linea.split(SEPARADOR, -1);
                if (campos.length != 3) {
                    throw new IOException("usuarios.csv, linea " + numeroLinea
                            + ": se esperaban 3 campos, hay " + campos.length);
                }
                try {
                    usuarios.add(new Usuario(
                            Integer.parseInt(campos[0].trim()),
                            Integer.parseInt(campos[1].trim()),
                            campos[2].trim()));
                } catch (RuntimeException e) {
                    throw new IOException("usuarios.csv, linea " + numeroLinea
                            + ": dato invalido (" + e.getMessage() + ")", e);
                }
            }
        }
        return usuarios;
    }

    public List<Pelicula> cargarPeliculas(Path archivo) throws IOException {
        List<Pelicula> peliculas = new ArrayList<>();
        try (BufferedReader lector = abrir(archivo)) {
            validarCabecera(lector, "peliculas.csv", CABECERA_PELICULAS);
            String linea;
            int numeroLinea = 1;
            while ((linea = lector.readLine()) != null) {
                numeroLinea++;
                if (linea.trim().isEmpty()) continue;
                String[] campos = linea.split(SEPARADOR, -1);
                if (campos.length != 10) {
                    throw new IOException("peliculas.csv, linea " + numeroLinea
                            + ": se esperaban 10 campos, hay " + campos.length);
                }
                try {
                    peliculas.add(new Pelicula(
                            Integer.parseInt(campos[0].trim()),
                            campos[1].trim(),
                            Genero.desdeTexto(campos[2]),
                            Integer.parseInt(campos[3].trim()),
                            Clasificacion.desdeTexto(campos[4]),
                            Integer.parseInt(campos[5].trim()),
                            campos[6].trim(),
                            campos[7].trim(),
                            campos[8].trim(),
                            separarActores(campos[9])));
                } catch (RuntimeException e) {
                    throw new IOException("peliculas.csv, linea " + numeroLinea + ": dato invalido (" + e.getMessage() + ")", e);
                }
            }
        }
        return peliculas;
    }

    public List<Interaccion> cargarInteracciones(Path archivo) throws IOException {
        List<Interaccion> interacciones = new ArrayList<>();
        try (BufferedReader lector = abrir(archivo)) {
            validarCabecera(lector, "interacciones.csv", CABECERA_INTERACCIONES);
            String linea;
            int numeroLinea = 1;
            while ((linea = lector.readLine()) != null) {
                numeroLinea++;
                if (linea.trim().isEmpty()) continue;
                String[] campos = linea.split(SEPARADOR, -1);
                if (campos.length != 9) {
                    throw new IOException("interacciones.csv, linea " + numeroLinea
                            + ": se esperaban 9 campos, hay " + campos.length);
                }
                try {
                    interacciones.add(new Interaccion(
                            Integer.parseInt(campos[0].trim()),   // id_interaccion (PK)
                            Integer.parseInt(campos[1].trim()),   // id_usuario (FK)
                            Integer.parseInt(campos[2].trim()),   // id_pelicula (FK)
                            calificacion(campos[3]),               // vacio = sin calificacion
                            LocalDate.parse(campos[4].trim()),
                            esCierto(campos[5]),                   // visto
                            Integer.parseInt(campos[6].trim()),   // minutos_vistos
                            esCierto(campos[7]),                   // guardado_favoritos
                            Integer.parseInt(campos[8].trim())));  // veces_vista
                } catch (RuntimeException e) {
                    throw new IOException("interacciones.csv, linea " + numeroLinea
                            + ": dato invalido (" + e.getMessage() + ")", e);
                }
            }
        }
        return interacciones;
    }

    public List<Preferencias> cargarPreferencias(Path archivo) throws IOException {
        List<Preferencias> preferencias = new ArrayList<>();
        try (BufferedReader lector = abrir(archivo)) {
            validarCabecera(lector, "preferencias.csv", CABECERA_PREFERENCIAS);
            String linea;
            int numeroLinea = 1;
            while ((linea = lector.readLine()) != null) {
                numeroLinea++;
                if (linea.trim().isEmpty()) continue;
                String[] campos = linea.split(SEPARADOR, -1);
                if (campos.length != 6) {
                    throw new IOException("preferencias.csv, linea " + numeroLinea
                            + ": se esperaban 6 campos, hay " + campos.length);
                }
                try {
                    preferencias.add(new Preferencias(
                            Integer.parseInt(campos[0].trim()),   // id_usuario (FK)
                            generoOpcional(campos[1]),
                            generoOpcional(campos[2]),
                            campos[3].trim(),
                            campos[4].trim(),
                            campos[5].trim()));
                } catch (RuntimeException e) {
                    throw new IOException("preferencias.csv, linea " + numeroLinea
                            + ": dato invalido (" + e.getMessage() + ")", e);
                }
            }
        }
        return preferencias;
    }

    /**
     * Valida la primera fila antes de leer datos. Sin esto, un CSV con las
     * columnas cambiadas se cargaria con valores desplazados sin avisar.
     */
    private static void validarCabecera(BufferedReader lector, String nombreArchivo,
                                        String[] esperada) throws IOException {
        String linea = lector.readLine();
        if (linea == null) {
            throw new IOException(nombreArchivo + ": esta vacio (falta la cabecera)");
        }
        String[] real = linea.split(SEPARADOR, -1);
        if (real.length != esperada.length) {
            throw new IOException(nombreArchivo + ": cabecera con " + real.length
                    + " columnas, se esperaban " + esperada.length);
        }
        for (int i = 0; i < esperada.length; i++) {
            String campo = real[i].replace("\uFEFF", "").trim(); // BOM UTF-8
            if (!campo.equalsIgnoreCase(esperada[i])) {
                throw new IOException(nombreArchivo + ": columna " + (i + 1)
                        + " es '" + campo + "', se esperaba '" + esperada[i] + "'");
            }
        }
    }

    /**
     * Genera los cuatro CSV si faltan. Asi el programa funciona sin que la
     * entrega tenga que incluir archivos .csv. interacciones.csv se construye
     * con 1000 filas deterministas; los otros tres son datos de ejemplo fijos.
     * El contenido se escribe en UTF-8 con '\n'.
     */
    private static void asegurarDatos(Path archivo) throws IOException {
        if (Files.exists(archivo)) {
            return;
        }
        String nombre = archivo.getFileName().toString();
        String contenido;
        switch (nombre) {
            case "usuarios.csv":      contenido = DATOS_USUARIOS; break;
            case "peliculas.csv":     contenido = DATOS_PELICULAS; break;
            case "interacciones.csv": contenido = datosInteracciones(); break;
            case "preferencias.csv":  contenido = DATOS_PREFERENCIAS; break;
            default: return; // cualquier otro archivo conserva su error habitual
        }
        Path carpeta = archivo.getParent();
        if (carpeta != null) {
            Files.createDirectories(carpeta);
        }
        Files.write(archivo, contenido.getBytes(StandardCharsets.UTF_8));
    }

    private static BufferedReader abrir(Path archivo) throws IOException {
        Objects.requireNonNull(archivo, "La ruta del CSV no puede ser null");
        asegurarDatos(archivo);
        if (!Files.exists(archivo)) {
            throw new IOException("No existe el archivo CSV: " + archivo);
        }
        return Files.newBufferedReader(archivo, StandardCharsets.UTF_8);
    }

    private static List<String> separarActores(String campo) {
        List<String> actores = new ArrayList<>();
        for (String nombre : campo.split(SEPARADOR_ACTORES, -1)) {
            if (!nombre.trim().isEmpty()) actores.add(nombre.trim());
        }
        return actores;
    }

    private static int calificacion(String campo) {
        String texto = campo.trim();
        return texto.isEmpty() || "-".equals(texto) ? 0 : Integer.parseInt(texto);
    }

    private static boolean esCierto(String campo) {
        String texto = campo.trim().toLowerCase(Locale.ROOT);
        return "si".equals(texto) || "s\u00ed".equals(texto) || "true".equals(texto)
                || "1".equals(texto) || "s".equals(texto);
    }

    private static Genero generoOpcional(String campo) {
        String texto = campo.trim();
        if (texto.isEmpty() || "-".equals(texto)
                || "(sin definir)".equalsIgnoreCase(texto)
                || "sin definir".equalsIgnoreCase(texto)) {
            return null;
        }
        return Genero.desdeTexto(texto);
    }

    /** Util para depurar: muestra los encabezados que espera cada archivo. */
    public static String encabezadosEsperados() {
        return String.join(System.lineSeparator(),
                "usuarios.csv: id_usuario;edad;pais",
                "peliculas.csv: id_pelicula;titulo;genero;duracion_min;clasificacion;anio;pais_origen;casa_productora;idioma_original;actores",
                "interacciones.csv: id_interaccion;id_usuario;id_pelicula;calificacion;fecha;visto;minutos_vistos;guardado_favoritos;veces_vista",
                "preferencias.csv: id_usuario;genero_favorito;genero_secundario;idioma_favorito;actor_favorito;fecha_calculo");
    }
}
