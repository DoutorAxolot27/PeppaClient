package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.naming.directory.Attribute;
import javax.naming.directory.InitialDirContext;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Hashtable;

/**
 * "Server List Ping" do Minecraft: o mesmo pedido que a lista de servidores do jogo faz.
 * Devolve se está online, MOTD, jogadores, versão, latência e o ícone do servidor.
 */
public final class ServerPing {
    public record Status(boolean online, String motd, int players, int maxPlayers, String version, long pingMs,
                         byte[] favicon, String error) {
        static Status offline(String error) {
            return new Status(false, "", 0, 0, "", -1, null, error);
        }
    }

    private record HostPort(String host, int port) {}

    private ServerPing() {}

    public static Status ping(String address) {
        if (address == null || address.isBlank()) return Status.offline("endereço vazio");
        HostPort hp = resolve(address.trim());
        try (Socket s = new Socket()) {
            long t0 = System.nanoTime();
            s.connect(new InetSocketAddress(hp.host(), hp.port()), 4000);
            long connectMs = (System.nanoTime() - t0) / 1_000_000;
            s.setSoTimeout(5000);
            DataOutputStream out = new DataOutputStream(s.getOutputStream());
            DataInputStream in = new DataInputStream(s.getInputStream());

            ByteArrayOutputStream hs = new ByteArrayOutputStream();
            DataOutputStream h = new DataOutputStream(hs);
            writeVarInt(h, 0x00);           // pacote Handshake
            writeVarInt(h, 47);             // versão do protocolo (qualquer uma serve para status)
            writeString(h, hp.host());
            h.writeShort(hp.port());
            writeVarInt(h, 1);              // próximo estado: status
            packet(out, hs.toByteArray());
            packet(out, new byte[]{0x00});  // Status Request

            readVarInt(in);                 // tamanho
            if (readVarInt(in) != 0x00) return Status.offline("resposta inesperada");
            byte[] json = new byte[readVarInt(in)];
            in.readFully(json);

            long pingMs = connectMs;
            try {
                long t1 = System.nanoTime();
                ByteArrayOutputStream pb = new ByteArrayOutputStream();
                DataOutputStream p = new DataOutputStream(pb);
                writeVarInt(p, 0x01);
                p.writeLong(t1);
                packet(out, pb.toByteArray());
                readVarInt(in);
                readVarInt(in);
                in.readLong();
                pingMs = (System.nanoTime() - t1) / 1_000_000;
            } catch (IOException ignored) {
                // alguns servidores fecham sem responder o ping; fica a latência da conexão
            }
            return parse(new String(json, StandardCharsets.UTF_8), pingMs);
        } catch (IOException e) {
            return Status.offline(e.getMessage() == null ? "sem resposta" : e.getMessage());
        }
    }

    private static Status parse(String text, long pingMs) {
        JsonObject o = Json.parse(text);
        JsonObject players = Json.obj(o, "players");
        JsonObject version = Json.obj(o, "version");
        byte[] icon = null;
        String fav = Json.str(o, "favicon");
        if (fav != null && fav.contains(",")) {
            try {
                icon = Base64.getMimeDecoder().decode(fav.substring(fav.indexOf(',') + 1));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return new Status(true, flatten(o.get("description")).replaceAll("§.", "").trim(),
                (int) Json.num(players, "online", 0), (int) Json.num(players, "max", 0),
                Json.str(version, "name") == null ? "" : Json.str(version, "name").replaceAll("§.", ""),
                pingMs, icon, null);
    }

    /** MOTD pode ser texto simples ou componentes {"text":..,"extra":[..]}. */
    static String flatten(JsonElement e) {
        if (e == null || e.isJsonNull()) return "";
        if (e.isJsonPrimitive()) return e.getAsString();
        if (e.isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement x : e.getAsJsonArray()) sb.append(flatten(x));
            return sb.toString();
        }
        JsonObject o = e.getAsJsonObject();
        StringBuilder sb = new StringBuilder(Json.str(o, "text") == null ? "" : Json.str(o, "text"));
        JsonArray extra = Json.arr(o, "extra");
        if (extra != null) sb.append(flatten(extra));
        return sb.toString();
    }

    /** "host", "host:porta" ou registro SRV _minecraft._tcp.host. */
    private static HostPort resolve(String address) {
        int c = address.lastIndexOf(':');
        if (c > 0 && address.indexOf(':') == c) {
            try {
                return new HostPort(address.substring(0, c), Integer.parseInt(address.substring(c + 1)));
            } catch (NumberFormatException ignored) {
            }
        }
        try {
            Hashtable<String, String> env = new Hashtable<>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            env.put("com.sun.jndi.dns.timeout.initial", "1500");
            env.put("com.sun.jndi.dns.timeout.retries", "1");
            Attribute srv = new InitialDirContext(env)
                    .getAttributes("_minecraft._tcp." + address, new String[]{"SRV"}).get("SRV");
            if (srv != null && srv.size() > 0) {
                String[] p = srv.get(0).toString().split(" ");
                String host = p[3].endsWith(".") ? p[3].substring(0, p[3].length() - 1) : p[3];
                return new HostPort(host, Integer.parseInt(p[2]));
            }
        } catch (Exception ignored) {
            // sem SRV: usa a porta padrão
        }
        return new HostPort(address, 25565);
    }

    private static void packet(DataOutputStream out, byte[] data) throws IOException {
        writeVarInt(out, data.length);
        out.write(data);
        out.flush();
    }

    private static void writeString(DataOutputStream out, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, b.length);
        out.write(b);
    }

    static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    static int readVarInt(DataInputStream in) throws IOException {
        int value = 0;
        int shift = 0;
        byte b;
        do {
            b = in.readByte();
            value |= (b & 0x7F) << shift;
            shift += 7;
            if (shift > 35) throw new IOException("VarInt grande demais");
        } while ((b & 0x80) != 0);
        return value;
    }
}
