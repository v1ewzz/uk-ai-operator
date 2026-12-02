package ru.ukai.ukai.llm;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

/** HTTP-клиент для внешних сервисов; опционально без проверки цепочки TLS. */
public final class LlmHttp {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LlmHttp.class);
    private static final java.util.concurrent.atomic.AtomicBoolean WARNED = new java.util.concurrent.atomic.AtomicBoolean();

    private LlmHttp() {
    }

    public static HttpClient client(boolean verifySsl) {
        if (verifySsl) {
            return HttpClient.newHttpClient();
        }
        if (WARNED.compareAndSet(false, true)) {
            log.warn("Проверка TLS-сертификата внешних API ОТКЛЮЧЕНА (VERIFY_SSL=false): ключи и тексты жителей "
                    + "уходят по непроверенному каналу. Только для прототипа — для пилота подключите "
                    + "корневой сертификат НУЦ Минцифры и включите проверку.");
        }
        TrustManager[] trustAll = new TrustManager[]{new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        }};
        try {
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, trustAll, new SecureRandom());
            return HttpClient.newBuilder().sslContext(ctx).build();
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось создать HTTP-клиент", e);
        }
    }
}
