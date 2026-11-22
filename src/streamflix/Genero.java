package streamflix;

import java.text.Normalizer;
import java.util.Locale;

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
        String normalizado = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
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
