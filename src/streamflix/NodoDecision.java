package streamflix;

import java.util.Objects;

public class NodoDecision {
    private final String descripcion;
    private final Condicion condicion;
    private final NodoDecision si;
    private final NodoDecision no;
    private final Boolean recomendacion;

    private NodoDecision(String descripcion, Condicion condicion,
                         NodoDecision si, NodoDecision no, Boolean recomendacion) {
        this.descripcion = Objects.requireNonNull(descripcion, "La descripcion no puede ser null");
        if (recomendacion == null) {
            Objects.requireNonNull(condicion, "Una decision necesita una condicion");
            Objects.requireNonNull(si, "Una decision necesita la rama si");
            Objects.requireNonNull(no, "Una decision necesita la rama no");
        }
        this.condicion = condicion;
        this.si = si;
        this.no = no;
        this.recomendacion = recomendacion;
    }

    public static NodoDecision hoja(boolean recomendar, String descripcion) {
        return new NodoDecision(descripcion, null, null, null, recomendar);
    }

    public static NodoDecision decision(String descripcion, Condicion condicion,
                                        NodoDecision si, NodoDecision no) {
        return new NodoDecision(descripcion, condicion, si, no, null);
    }

    public boolean esHoja() {
        return recomendacion != null;
    }

    public boolean isRecomendar() {
        return Boolean.TRUE.equals(recomendacion);
    }

    public String getDescripcion() { return descripcion; }
    public Condicion getCondicion() { return condicion; }
    public NodoDecision getSi() { return si; }
    public NodoDecision getNo() { return no; }
}
