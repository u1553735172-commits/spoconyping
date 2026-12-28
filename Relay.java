package pl.kping;

import com.google.gson.Gson;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Minimalny klient MQTT: gracze z tym samym kodem i serwerem sluchaja tego samego tematu. */
public class Relay {
    private static final String HOST = "broker.hivemq.com";
    private static final int PORT = 1883;

    private volatile String room = "";
    private volatile Socket socket;
    private volatile String topic;
    private volatile SecretKeySpec key;
    private volatile OutputStream out;
    public volatile boolean connected;
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> daemon(r, "kping-send"));

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    void start() {
        daemon(this::loop, "kping-read").start();
        Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "kping-alive"))
                .scheduleAtFixedRate(() -> { if (connected) write(0xC0, new byte[0]); }, 20, 20, TimeUnit.SECONDS);
    }

    void setRoom(String code, String server) {
        String next = code.isEmpty() ? "" : code + "|" + server;
        if (next.equals(room)) return;
        room = next;
        connected = false;
        KPing.PINGS.clear();
        close();
    }

    private void close() {
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
    }

    private void loop() {
        while (true) {
            String current = room;
            try {
                if (current.isEmpty()) { Thread.sleep(500); continue; }
                PBEKeySpec spec = new PBEKeySpec(current.toCharArray(), "kping-v1".getBytes(), 100_000, 384);
                byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
                key = new SecretKeySpec(Arrays.copyOfRange(derived, 0, 16), "AES");
                topic = "kping/v1/" + HexFormat.of().formatHex(derived, 16, 48);

                try (Socket s = new Socket()) {
                    socket = s;
                    s.connect(new InetSocketAddress(HOST, PORT), 5000);
                    s.setSoTimeout(60000);
                    out = s.getOutputStream();
                    DataInputStream in = new DataInputStream(s.getInputStream());

                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    DataOutputStream d = new DataOutputStream(b);
                    d.writeUTF("MQTT");
                    d.writeByte(4);
                    d.writeByte(2);
                    d.writeShort(60);
                    d.writeUTF("kp" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
                    write(0x10, b.toByteArray());

                    b.reset();
                    d.writeShort(1);
                    d.writeUTF(topic);
                    d.writeByte(0);
                    write(0x82, b.toByteArray());

                    while (current.equals(room)) {
                        int header = in.readUnsignedByte();
                        int len = 0, shift = 0, digit;
                        do {
                            digit = in.readUnsignedByte();
                            len |= (digit & 127) << shift;
                            shift += 7;
                        } while ((digit & 128) != 0 && shift < 28);
                        if (len > 4096) throw new IOException("za duzy pakiet");
                        byte[] body = in.readNBytes(len);
                        if (header >> 4 == 9) connected = true;
                        if (header >> 4 == 3) receive(body);
                    }
                }
            } catch (Exception ignored) { }
            connected = false;
            try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
        }
    }

    private void receive(byte[] body) {
        try {
            int start = 2 + (((body[0] & 255) << 8) | (body[1] & 255));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, body, start, 12));
            byte[] plain = c.doFinal(body, start + 12, body.length - start - 12);
            KPing.Ping p = new Gson().fromJson(new String(plain, StandardCharsets.UTF_8), KPing.Ping.class);
            if (p.name() == null || p.name().length() > 16 || p.dim() == null) return;
            if (p.name().equals(net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername())) return;
            // czas lokalny, zeby rozne zegary nie psuly znikania pingu
            KPing.add(new KPing.Ping(p.name(), p.x(), p.y(), p.z(), p.dim(), System.currentTimeMillis()));
        } catch (Exception ignored) { }
    }

    void send(KPing.Ping p) {
        sender.execute(() -> {
            if (!connected) return;
            try {
                byte[] iv = new byte[12];
                new SecureRandom().nextBytes(iv);
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                DataOutputStream d = new DataOutputStream(b);
                d.writeUTF(topic);
                d.write(iv);
                d.write(c.doFinal(new Gson().toJson(p).getBytes(StandardCharsets.UTF_8)));
                write(0x30, b.toByteArray());
            } catch (Exception ignored) { }
        });
    }

    private synchronized void write(int header, byte[] body) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            b.write(header);
            int len = body.length;
            do {
                int digit = len % 128;
                len /= 128;
                b.write(len > 0 ? digit | 128 : digit);
            } while (len > 0);
            b.write(body);
            out.write(b.toByteArray());
            out.flush();
        } catch (Exception e) {
            close();
        }
    }
}
