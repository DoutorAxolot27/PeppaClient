package peppa.core;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.sun.jna.platform.win32.Crypt32Util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Logins e chaves do config.json ficam cifrados pelo Windows (DPAPI): só o mesmo usuário, neste PC, consegue abrir.
 * Copiar o config.json para outro lugar não leva a conta junto. Nos outros sistemas ficam como antes.
 */
public final class Secrets {
    private static final String PREFIX = "dpapi:";

    private Secrets() {}

    public static String protect(String plain) {
        if (plain == null || plain.isEmpty() || plain.startsWith(PREFIX) || OS.KIND != OS.Kind.WINDOWS) return plain;
        try {
            byte[] enc = Crypt32Util.cryptProtectData(plain.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.getEncoder().encodeToString(enc);
        } catch (RuntimeException | LinkageError e) {
            return plain; // melhor continuar logado do que perder a conta
        }
    }

    /** @return o valor, ou null se foi cifrado em outro PC/usuário (a pessoa só precisa entrar de novo) */
    public static String reveal(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) return stored;
        try {
            byte[] enc = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            return new String(Crypt32Util.cryptUnprotectData(enc), StandardCharsets.UTF_8);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Para os campos de texto que não podem ir abertos para o arquivo: @JsonAdapter(Secrets.Field.class). */
    public static final class Field extends TypeAdapter<String> {
        @Override
        public void write(JsonWriter out, String value) throws IOException {
            if (value == null) out.nullValue();
            else out.value(protect(value));
        }

        @Override
        public String read(JsonReader in) throws IOException {
            if (in.peek() == JsonToken.NULL) {
                in.nextNull();
                return null;
            }
            return reveal(in.nextString());
        }
    }
}
