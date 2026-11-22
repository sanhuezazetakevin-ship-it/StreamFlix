package streamflix;

import java.util.Locale;

public enum Clasificacion {
    G,
    PG,
    PG_13,
    R,
    NC_17;

    public static Clasificacion desdeTexto(String texto) {
        String normalizado = texto.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        return Clasificacion.valueOf(normalizado);
    }

    public boolean esAptaParaMenorDe13() {
        return this == G || this == PG;
    }

    public boolean esRestringida() {
        return this == R || this == NC_17;
    }
}
