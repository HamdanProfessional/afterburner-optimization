package com.afterburner.loader.forge;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class LiveNetwork {
    private static final String SELF = "com/afterburner/loader/forge/LiveNetwork";
    private static final Set<String> CONNECTIONS = Set.of("java/net/URLConnection", "java/net/HttpURLConnection", "javax/net/ssl/HttpsURLConnection");
    private static final Set<String> CONNECTION_WAITS = Set.of("connect()V", "getInputStream()Ljava/io/InputStream;",
            "getOutputStream()Ljava/io/OutputStream;", "getContentLength()I", "getContentLengthLong()J", "getContentType()Ljava/lang/String;",
            "getContentEncoding()Ljava/lang/String;", "getHeaderField(Ljava/lang/String;)Ljava/lang/String;", "getHeaderFields()Ljava/util/Map;",
            "getLastModified()J", "getDate()J", "getContent()Ljava/lang/Object;");
    private static final Set<String> HTTP_WAITS = Set.of("getResponseCode()I", "getResponseMessage()Ljava/lang/String;");
    private static final String OPEN_STREAM = "openStream()Ljava/io/InputStream;";
    private static final String SEND = "send(Ljava/net/http/HttpRequest;Ljava/net/http/HttpResponse$BodyHandler;)Ljava/net/http/HttpResponse;";

    private static final ExecutorService HELPERS = Executors.newCachedThreadPool(task -> {
        final Thread thread = new Thread(task, "Afterburner live mod network");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile @Nullable Thread held;

    private LiveNetwork() {
    }

    static void hold() {
        held = Thread.currentThread();
    }

    static void release() {
        held = null;
    }

    static boolean mentionedBy(final String text) {
        return text.contains("URLConnection") || text.contains("java/net/URL") || text.contains("java/net/http/HttpClient");
    }

    static boolean rewrite(final ClassNode node) {
        boolean changed = false;
        for (final MethodNode method : node.methods) {
            if (method.instructions == null) {
                continue;
            }
            for (final AbstractInsnNode insn : method.instructions) {
                if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                    continue;
                }
                final MethodInsnNode call = (MethodInsnNode) insn;
                final String signature = call.name + call.desc;
                final String receiver;
                if (CONNECTIONS.contains(call.owner) && CONNECTION_WAITS.contains(signature)) {
                    receiver = "Ljava/net/URLConnection;";
                } else if (CONNECTIONS.contains(call.owner) && !call.owner.equals("java/net/URLConnection") && HTTP_WAITS.contains(signature)) {
                    receiver = "Ljava/net/HttpURLConnection;";
                } else if (call.owner.equals("java/net/URL") && signature.equals(OPEN_STREAM)) {
                    receiver = "Ljava/net/URL;";
                } else if (call.owner.equals("java/net/http/HttpClient") && signature.equals(SEND)) {
                    receiver = "Ljava/net/http/HttpClient;";
                } else {
                    continue;
                }
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = SELF;
                call.desc = "(" + receiver + call.desc.substring(1);
                call.itf = false;
                changed = true;
            }
        }
        return changed;
    }

    public static void connect(final URLConnection connection) throws IOException {
        call(() -> {
            connection.connect();
            return null;
        });
    }

    public static InputStream getInputStream(final URLConnection connection) throws IOException {
        return call(connection::getInputStream);
    }

    public static OutputStream getOutputStream(final URLConnection connection) throws IOException {
        return call(connection::getOutputStream);
    }

    public static int getContentLength(final URLConnection connection) {
        return call(connection::getContentLength);
    }

    public static long getContentLengthLong(final URLConnection connection) {
        return call(connection::getContentLengthLong);
    }

    public static String getContentType(final URLConnection connection) {
        return call(connection::getContentType);
    }

    public static String getContentEncoding(final URLConnection connection) {
        return call(connection::getContentEncoding);
    }

    public static String getHeaderField(final URLConnection connection, final String name) {
        return call(() -> connection.getHeaderField(name));
    }

    public static Map<String, java.util.List<String>> getHeaderFields(final URLConnection connection) {
        return call(connection::getHeaderFields);
    }

    public static long getLastModified(final URLConnection connection) {
        return call(connection::getLastModified);
    }

    public static long getDate(final URLConnection connection) {
        return call(connection::getDate);
    }

    public static Object getContent(final URLConnection connection) throws IOException {
        return call(connection::getContent);
    }

    public static int getResponseCode(final HttpURLConnection connection) throws IOException {
        return call(connection::getResponseCode);
    }

    public static String getResponseMessage(final HttpURLConnection connection) throws IOException {
        return call(connection::getResponseMessage);
    }

    public static InputStream openStream(final URL url) throws IOException {
        return call(url::openStream);
    }

    public static <T> HttpResponse<T> send(final HttpClient client, final HttpRequest request, final HttpResponse.BodyHandler<T> handler)
            throws IOException, InterruptedException {
        return call(() -> client.send(request, handler));
    }

    private interface Io<T> {
        T call() throws Exception;
    }

    private static <T> T call(final Io<T> io) {
        if (Thread.currentThread() != held) {
            try {
                return io.call();
            } catch (final Exception e) {
                throw LiveNetwork.<RuntimeException>sneaky(e);
            }
        }
        final Future<T> future = HELPERS.submit(io::call);
        try {
            return await(future);
        } catch (final ExecutionException e) {
            throw LiveNetwork.<RuntimeException>sneaky(e.getCause());
        }
    }

    static <T> T await(final Future<T> future) throws ExecutionException {
        final boolean client = FMLEnvironment.dist.isClient();
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return future.get(100, TimeUnit.MILLISECONDS);
                } catch (final TimeoutException e) {
                    if (client) {
                        WindowHeartbeat.beat();
                    }
                } catch (final InterruptedException e) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E sneaky(final Throwable t) throws E {
        throw (E) t;
    }
}
