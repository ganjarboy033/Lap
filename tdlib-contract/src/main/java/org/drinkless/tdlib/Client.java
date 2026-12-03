package org.drinkless.tdlib;

/**
 * Compile-only Java signature contract matching org.drinkless.tdlib.Client from third_party/tdlib.
 * Excluded from APK packaging (attached via compileOnly when generated tdlib/java and app/libs are absent).
 */
public final class Client {
    public interface ResultHandler {
        void onResult(TdApi.Object object);
    }

    public interface ExceptionHandler {
        void onException(Throwable e);
    }

    private Client() {
    }

    public static Client create(
        ResultHandler updateHandler,
        ExceptionHandler updateExceptionHandler,
        ExceptionHandler defaultExceptionHandler
    ) {
        throw new UnsupportedOperationException("Compile-only TDLib contract: build third_party/tdlib or supply tdlib.aar in app/libs/.");
    }

    public void send(TdApi.Function query, ResultHandler resultHandler, ExceptionHandler exceptionHandler) {
        throw new UnsupportedOperationException("Compile-only TDLib contract: build third_party/tdlib or supply tdlib.aar in app/libs/.");
    }

    public void send(TdApi.Function query, ResultHandler resultHandler) {
        send(query, resultHandler, null);
    }
}
