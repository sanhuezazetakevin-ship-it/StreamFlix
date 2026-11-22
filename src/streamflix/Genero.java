package streamflix;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;

public enum Genero {
    ANIMACION,
    COMEDIA_FAMILIAR,
    ACCION,
    AVENTURA,
    DRAMA,
    CIENCIA_FICCION,
    TERROR,
    ROMANCE,
    DOCUMENTAL,
    SUSPENSO;

    public static Genero desdeTexto(String texto) {
        String normalizado = Normalizer.normalize(
                Objects.requireNonNull(texto, "El genero no puede ser null").trim(),
                Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replace(' ', '_')
                .replace('-', '_');
        return Genero.valueOf(normalizado);
    }

    public boolean esInfantil() {
        return this == ANIMACION || this == COMEDIA_FAMILIAR;
    }
}
