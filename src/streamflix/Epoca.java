package streamflix;

public enum Epoca {
    CLASICA,
    MODERNA,
    RECIENTE;

    public static Epoca desdeAnio(int anio) {
        if (anio < 1990) return CLASICA;
        if (anio < 2010) return MODERNA;
        return RECIENTE;
    }
}
