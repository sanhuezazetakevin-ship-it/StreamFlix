package streamflix;

public enum Epoca {
    CLASICA,
    MODERNA,
    RECIENTE;

    private static final int ANIO_MODERNO = 1990;
    private static final int ANIO_RECIENTE = 2010;

    public static Epoca desdeAnio(int anio) {
        if (anio < ANIO_MODERNO) return CLASICA;
        if (anio < ANIO_RECIENTE) return MODERNA;
        return RECIENTE;
    }
}
