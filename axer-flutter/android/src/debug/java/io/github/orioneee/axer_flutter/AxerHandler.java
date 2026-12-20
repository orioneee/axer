package io.github.orioneee.axer_flutter;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.MethodChannel;
import io.github.orioneee.Axer;
import io.github.orioneee.AxerDatabaseKt;
import io.github.orioneee.Axer_jvmAndAndroidKt;
import io.github.orioneee.internal.ingest.AxerIngest;
import io.github.orioneee.internal.ingest.IngestedAnswer;
import io.github.orioneee.internal.ingest.IngestedBody;
import io.github.orioneee.internal.ingest.IngestedMock;
import io.github.orioneee.internal.ingest.IngestedRequest;
import io.github.orioneee.internal.ingest.IngestedRows;
import io.github.orioneee.internal.ingest.IngestedStore;
import io.github.orioneee.internal.ingest.IngestedStoreWriter;
import io.github.orioneee.internal.ingest.IngestedWebSocket;
import kotlin.Unit;

/** Hands what Dart captured to Axer. Created by name in {@link AxerFlutterPlugin}. */
public final class AxerHandler implements MethodChannel.MethodCallHandler {
    private static final long DART_TIMEOUT_SECONDS = 10;

    private final AxerIngest axer = AxerIngest.INSTANCE;
    private final MethodChannel channel;
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final Map<Long, IngestedRequest> requests = new ConcurrentHashMap<>();
    private final Map<Long, IngestedMock> mocks = new ConcurrentHashMap<>();
    private final Map<Long, IngestedWebSocket> sockets = new ConcurrentHashMap<>();
    private final Map<String, IngestedStore> stores = new ConcurrentHashMap<>();

    public AxerHandler(@NonNull MethodChannel channel) {
        this.channel = channel;
    }

    @Override
    public void onMethodCall(@NonNull MethodCall call, @NonNull MethodChannel.Result result) {
        try {
            if (call.method.equals("localAddress")) {
                result.success(Axer_jvmAndAndroidKt.getServerDetails(Axer.INSTANCE));
            } else if (call.method.equals("mock")) {
                result.success(mock(call));
            } else if (call.method.equals("mockEdit")) {
                result.success(editResponse(call));
            } else if (handle(call)) {
                result.success(null);
            } else {
                result.notImplemented();
            }
        } catch (RuntimeException e) {
            result.error("axer", e.toString(), null);
        }
    }

    private boolean handle(MethodCall call) {
        switch (call.method) {
            case "start":
                start(call);
                return true;
            case "open":
                Axer.INSTANCE.openAxerUI();
                return true;
            case "startServer":
                axer.startServer(integer(call, "port"), flag(call, "readOnly"));
                return true;
            case "stopServer":
                axer.stopServer();
                return true;
            case "startMcpServer":
                axer.startMcpServer(integer(call, "port"), flag(call, "readOnly"));
                return true;
            case "stopMcpServer":
                axer.stopMcpServer();
                return true;
            case "log":
                axer.recordLog(integer(call, "level"), call.argument("tag"), text(call, "message"), number(call, "time"));
                return true;
            case "error":
                axer.recordError(text(call, "name"), text(call, "message"), text(call, "stackTrace"), false);
                return true;
            case "registerDatabase":
                AxerDatabaseKt.registerDatabase(Axer.INSTANCE, text(call, "path"));
                return true;
            case "registerDatabaseConnection":
                registerDatabaseConnection(text(call, "name"));
                return true;
            case "databaseChanged":
                axer.onDatabaseChanged(text(call, "name"));
                return true;
            case "registerStore":
                registerStore(text(call, "name"), text(call, "group"), flag(call, "isEditable"));
                return true;
            case "storeUpdate":
                updateStore(text(call, "name"), call.argument("entries"));
                return true;
            default:
                return handleTraffic(call, number(call, "id"));
        }
    }

    private boolean handleTraffic(MethodCall call, long id) {
        IngestedRequest request;
        IngestedWebSocket socket;
        switch (call.method) {
            case "requestStart":
                request = axer.startRequest(
                        text(call, "method"), text(call, "url"), headers(call), body(call), number(call, "maxBodySize"),
                        mocks.get(id));
                if (request != null) requests.put(id, request);
                return true;
            case "mockDone":
                mocks.remove(id);
                return true;
            case "requestFinish":
                request = requests.remove(id);
                if (request != null) {
                    request.finish(integer(call, "status"), headers(call), body(call), call.argument("contentType"));
                }
                return true;
            case "requestFail":
                request = requests.remove(id);
                if (request != null) request.fail(text(call, "name"), text(call, "message"), text(call, "stackTrace"));
                return true;
            case "socketOpen":
                request = requests.remove(id);
                if (request != null) sockets.put(id, request.openWebSocket(headers(call)));
                return true;
            case "socketMessage":
                socket = sockets.get(id);
                if (socket == null) return true;
                byte[] data = call.argument("data");
                if (flag(call, "isText")) {
                    socket.onText(data, integer(call, "size"), flag(call, "isOutgoing"));
                } else {
                    socket.onBinary(data, integer(call, "size"), flag(call, "isOutgoing"));
                }
                return true;
            case "socketCloseSent":
                socket = sockets.get(id);
                if (socket != null) socket.onCloseSent(integer(call, "code"), call.argument("reason"));
                return true;
            case "socketClosed":
                socket = sockets.remove(id);
                if (socket != null) socket.onClosed(integer(call, "code"), call.argument("reason"));
                return true;
            case "socketFail":
                socket = sockets.remove(id);
                if (socket != null) socket.onFailure(text(call, "message"));
                return true;
            default:
                return false;
        }
    }

    private void start(MethodCall call) {
        // Dart starts again after a hot restart, and what the previous run was waiting for never comes.
        for (IngestedRequest request : requests.values()) request.fail("HotRestart", "The app was restarted", "");
        for (IngestedWebSocket socket : sockets.values()) socket.onFailure("The app was restarted");
        requests.clear();
        mocks.clear();
        sockets.clear();

        boolean areLogsOn = flag(call, "logs");
        Axer.INSTANCE.configure(config -> {
            config.setEnableRequestMonitor(flag(call, "requests"));
            config.setEnableExceptionMonitor(flag(call, "errors"));
            config.setEnableLogMonitor(areLogsOn);
            config.setRecordingLogs(areLogsOn);
            config.setEnableDatabaseMonitor(flag(call, "databases"));
            config.setEnableStorageMonitor(flag(call, "storage"));
            config.setEnableSecureStorageMonitor(flag(call, "secureStorage"));
            config.setSendNotification(flag(call, "notifications"));
            config.setAppName(call.argument("appName"));
            String accessToken = call.argument("accessToken");
            if (accessToken != null) config.setAccessToken(accessToken);
            return Unit.INSTANCE;
        });
        if (flag(call, "nativeCrashes")) Axer_jvmAndAndroidKt.installErrorHandler(Axer.INSTANCE);
    }

    /** What the mock rules want done with a request, or null to leave it alone. */
    @Nullable
    private Map<String, Object> mock(MethodCall call) {
        String method = text(call, "method");
        String url = text(call, "url");
        Map<String, Object> reply = new HashMap<>();
        if (!flag(call, "isBodyKnown") && axer.mockReadsBody(method, url)) {
            reply.put("needsBody", true);
            return reply;
        }
        IngestedMock mock = axer.mock(method, url, () -> call.argument("body"));
        if (mock == null) return null;
        mocks.put(number(call, "id"), mock);
        reply.put("delay", mock.getDelayMillis());
        reply.put("isTimeout", mock.isTimeout());
        reply.put("isNoInternet", mock.isNoInternet());
        reply.put("editsResponse", mock.getEditsResponse());
        reply.put("target", mock.getTarget());
        if (mock.getAnswer() != null) reply.put("answer", describe(mock.getAnswer()));
        return reply;
    }

    /** Changes to the server's response, or how much of its body is needed to make them. */
    @Nullable
    private Map<String, Object> editResponse(MethodCall call) {
        long id = number(call, "id");
        IngestedMock mock = mocks.get(id);
        if (mock == null) return null;
        String contentType = call.argument("contentType");
        byte[] body = call.argument("body");
        if (body == null && mock.needsBody(contentType, number(call, "size"))) {
            return Collections.singletonMap("maxBodySize", mock.getMaxBodySize());
        }
        IngestedAnswer answer = mock.edit(contentType, body);
        IngestedRequest request = requests.get(id);
        if (request != null && answer.getProblem() != null) request.onMockProblem(answer.getProblem());
        return describe(answer);
    }

    private static Map<String, Object> describe(IngestedAnswer answer) {
        Map<String, Object> result = new HashMap<>();
        result.put("status", answer.getStatus());
        result.put("reason", answer.getReason());
        result.put("headers", answer.getHeaders());
        result.put("body", answer.getBody());
        return result;
    }

    private void registerDatabaseConnection(String name) {
        axer.registerDatabase(name, (sql, arguments) -> {
            Map<String, Object> query = new HashMap<>();
            query.put("name", name);
            query.put("sql", sql);
            query.put("arguments", arguments);
            Map<?, ?> reply = (Map<?, ?>) askDart("databaseQuery", query);
            List<List<Object>> rows = new ArrayList<>();
            for (Object row : (List<?>) reply.get("rows")) {
                List<Object> values = new ArrayList<>();
                for (Object value : (List<?>) row) values.add(widen(value));
                rows.add(values);
            }
            List<String> columns = new ArrayList<>();
            for (Object column : (List<?>) reply.get("columns")) columns.add((String) column);
            return new IngestedRows(columns, rows);
        });
    }

    private void registerStore(String name, String group, boolean isEditable) {
        stores.put(name, axer.registerStore(name, group, isEditable, new IngestedStoreWriter() {
            @Override
            public void set(@NonNull String key, @NonNull Object value) {
                Map<String, Object> arguments = new HashMap<>();
                arguments.put("name", name);
                arguments.put("key", key);
                arguments.put("value", value);
                askDart("storeSet", arguments);
            }

            @Override
            public void remove(@NonNull String key) {
                Map<String, Object> arguments = new HashMap<>();
                arguments.put("name", name);
                arguments.put("key", key);
                askDart("storeRemove", arguments);
            }
        }));
    }

    private void updateStore(String name, Map<String, Object> entries) {
        IngestedStore store = stores.get(name);
        if (store == null) return;
        Map<String, Object> values = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : entries.entrySet()) values.put(entry.getKey(), widen(entry.getValue()));
        store.update(values);
    }

    /** Calls Dart and waits. Axer asks from its own threads, never from the main one, where Dart runs. */
    @Nullable
    private Object askDart(String method, Map<String, Object> arguments) {
        CompletableFuture<Object> reply = new CompletableFuture<>();
        mainThread.post(() -> channel.invokeMethod(method, arguments, new MethodChannel.Result() {
            @Override
            public void success(@Nullable Object result) {
                reply.complete(result);
            }

            @Override
            public void error(@NonNull String code, @Nullable String message, @Nullable Object details) {
                reply.completeExceptionally(new IllegalStateException(message));
            }

            @Override
            public void notImplemented() {
                reply.completeExceptionally(new IllegalStateException("The app doesn't answer"));
            }
        }));
        try {
            return reply.get(DART_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause() == null ? null : e.getCause().getMessage(), e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("The app didn't answer in " + DART_TIMEOUT_SECONDS + " seconds", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", e);
        }
    }

    /** Dart has one integer type; the channel picks the Java one by size. */
    private static Object widen(Object value) {
        return value instanceof Integer ? ((Integer) value).longValue() : value;
    }

    private static Map<String, String> headers(MethodCall call) {
        Map<String, String> headers = call.argument("headers");
        return headers == null ? Collections.emptyMap() : headers;
    }

    private static IngestedBody body(MethodCall call) {
        return new IngestedBody(call.argument("body"), number(call, "bodySize"));
    }

    private static String text(MethodCall call, String name) {
        String value = call.argument(name);
        return value == null ? "" : value;
    }

    private static long number(MethodCall call, String name) {
        Number value = call.argument(name);
        return value == null ? 0 : value.longValue();
    }

    private static int integer(MethodCall call, String name) {
        return (int) number(call, name);
    }

    private static boolean flag(MethodCall call, String name) {
        return Boolean.TRUE.equals(call.argument(name));
    }
}
