package com.miledock.module.appbackend.service.function;

import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionTestRespVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** 仅通过内部执行服务测试草稿，主服务不解释用户代码。 */
@Component
public class FunctionRuntimeClient {
    private static final ErrorCode NOT_CONFIGURED = new ErrorCode(503, "尚未配置 JavaScript 执行服务");
    private static final ErrorCode UNAVAILABLE = new ErrorCode(503, "JavaScript 执行服务暂不可用");
    private static final ErrorCode BUSY = new ErrorCode(429, "函数调试繁忙，请稍后重试");
    private static final int MAX_RESPONSE_BYTES = 80 * 1024;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final JsonMapper json;
    private final String endpoint;
    private final String token;

    public FunctionRuntimeClient(JsonMapper json,
                                 @Value("${miledock.app-function.runtime-url:}") String endpoint,
                                 @Value("${miledock.app-function.runtime-token:}") String token) {
        this.json = json;
        this.endpoint = endpoint;
        this.token = token;
    }

    /** 执行一次已授权的草稿，用户脚本错误作为调试结果返回。 */
    public FunctionTestRespVO execute(String source, JsonNode event) {
        require(!endpoint.isBlank() && token.length() >= 32, NOT_CONFIGURED);
        long started = System.nanoTime();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + token)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(Map.of("source", source, "event", event))))
                    .build();
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            require(response.statusCode() != 429, BUSY);
            require(response.statusCode() == 200 && response.body().length <= MAX_RESPONSE_BYTES, UNAVAILABLE);
            JsonNode body = json.readTree(response.body());
            require(body != null && body.isObject(), UNAVAILABLE);
            JsonNode success = body.path("success");
            if (success.isBoolean() && success.asBoolean() && body.has("result")) {
                return new FunctionTestRespVO(true, body.get("result"), null, elapsed(started));
            }
            JsonNode error = body.path("error");
            require(success.isBoolean() && !success.asBoolean() && error.isString(), UNAVAILABLE);
            return new FunctionTestRespVO(false, null, error.asString(), elapsed(started));
        } catch (HttpTimeoutException ex) {
            return new FunctionTestRespVO(false, null, "函数执行超时", elapsed(started));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw exception(UNAVAILABLE);
        } catch (IOException | JacksonException | IllegalArgumentException ex) {
            throw exception(UNAVAILABLE);
        }
    }

    private long elapsed(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
}
