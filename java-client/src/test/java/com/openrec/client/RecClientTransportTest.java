package com.openrec.client;

import com.openrec.proto.biz.push.ItemReq;
import com.openrec.proto.biz.recommend.RecommendReq;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.ForwardingSource;
import okio.Okio;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class RecClientTransportTest {
    @Test
    public void failedPushClosesBodyAndPreservesStatusWithBoundedDetail() {
        AtomicBoolean closed = new AtomicBoolean();
        RecClient client = client(503, new String(new char[4096]).replace('\0', 'x'), closed);
        try {
            client.pushItems(new ItemReq());
            fail("HTTP error must not return null");
        } catch (RecClientHttpException error) {
            assertEquals(503, error.getStatusCode());
            assertEquals(1024, error.getResponseBody().length());
        }
        assertTrue(closed.get());
    }

    @Test
    public void failedRecommendationClosesBody() {
        AtomicBoolean closed = new AtomicBoolean();
        try {
            client(429, "busy", closed).recommendItems(new RecommendReq());
            fail("HTTP error must not return null");
        } catch (RecClientHttpException error) {
            assertEquals(429, error.getStatusCode());
            assertEquals("busy", error.getResponseBody());
        }
        assertTrue(closed.get());
    }

    @Test
    public void malformedSuccessfulResponseStillClosesBody() {
        AtomicBoolean closed = new AtomicBoolean();
        try {
            client(200, "{", closed).pushItems(new ItemReq());
            fail("invalid JSON must fail");
        } catch (RuntimeException expected) {
            assertTrue(closed.get());
        }
    }

    @Test
    public void nullSuccessfulResponseFailsAndClosesBody() {
        AtomicBoolean closed = new AtomicBoolean();
        try {
            client(200, "null", closed).pushItems(new ItemReq());
            fail("null JSON must fail");
        } catch (RuntimeException expected) {
            assertTrue(closed.get());
        }
    }

    @Test
    public void sharedRecommendationContract() throws IOException {
        String payload = Files.readString(Path.of("../testdata/recommend.json"));
        RecClient client = client(200, payload, new AtomicBoolean());
        var data = client.recommendItems(new RecommendReq()).getData();
        assertEquals("list-42", data.getContext().getTraceId());
        assertEquals("0a1b2c3d", data.getContext().getAb_id());
        assertEquals("B", data.getContext().getGroup_id());
        assertEquals(12, data.getRecallDiagnostics().get(0).getCandidateCount());
        assertEquals(0.9, data.getResults().get(0).getRecallFusionScore(), 0.0);
        assertNull(data.getResults().get(0).getRankScore());
        assertEquals("i1", data.getDetailInfos().get(0).getId());
        assertEquals(12, client(200, payload, new AtomicBoolean()).recommendUsers(new RecommendReq()).getData()
                .getRecallDiagnostics().get(0).getCandidateCount());
    }

    private RecClient client(int status, String text, AtomicBoolean closed) {
        BufferedSource source = Okio.buffer(new ForwardingSource(new Buffer().writeUtf8(text)) {
            @Override
            public void close() throws IOException {
                closed.set(true);
                super.close();
            }
        });
        ResponseBody body = new ResponseBody() {
            @Override
            public MediaType contentType() {
                return MediaType.parse("application/json");
            }
            @Override
            public long contentLength() {
                return text.length();
            }
            @Override
            public BufferedSource source() {
                return source;
            }
        };
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertFalse(chain.request().url().encodedPath().startsWith("//"));
            return new Response.Builder()
                    .request(chain.request()).protocol(Protocol.HTTP_1_1).code(status)
                    .message("test").body(body).build();
        }).build();
        return new RecClient("http://openrec.test/", http);
    }
}
