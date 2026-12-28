import io
import json
import unittest
from pathlib import Path
from urllib.error import HTTPError, URLError

from openrec import (
    Event,
    EventRequest,
    Item,
    ItemRequest,
    JsonRequest,
    PushCmd,
    RecClient,
    RecClientHttpException,
    RecommendRequest,
    User,
    UserRequest,
)


class Response(io.BytesIO):
    def __enter__(self):
        return self

    def __exit__(self, *_args):
        self.close()


class Opener:
    def __init__(self):
        self.requests = []

    def open(self, request, timeout=None):
        self.requests.append((request, timeout))
        if request.full_url.endswith("/api/recommend/user"):
            details = [{"id": "u2", "deviceId": "d2"}]
        elif "/api/recommend" in request.full_url:
            details = [
                {"id": "i2", "pubTime": "123", "subcategory": "science"}
            ]
        else:
            return Response(b'{"code":200,"status":true,"msg":"","data":"ok"}')
        body = {
            "code": 200,
            "status": True,
            "msg": "",
            "data": {
                "results": [{"id": "i2", "score": 1.5, "rankScore": 0.8}],
                "detailInfos": details,
            },
        }
        return Response(json.dumps(body).encode())


class RecClientTest(unittest.TestCase):
    def test_paths_payloads_and_typed_responses(self):
        opener = Opener()
        client = RecClient("http://openrec.test/", opener=opener, timeout=2)

        self.assertTrue(
            client.push_items(
                ItemRequest(
                    data=[Item(id="i1", pub_time="123", ext_fields={"x": 1})]
                )
            ).status
        )
        self.assertTrue(
            client.push_users(UserRequest(data=[User(id="u1")])).status
        )
        self.assertTrue(
            client.push_events(EventRequest(data=[Event(user_id="u1")])).status
        )
        self.assertEqual(
            client.recommend(RecommendRequest(scene="s"))
            .data.results[0]
            .rank_score,
            0.8,
        )
        self.assertEqual(
            client.recommend_items(RecommendRequest(debug=True))
            .data.detail_infos[0]
            .pub_time,
            "123",
        )
        self.assertEqual(
            client.recommend_users(RecommendRequest())
            .data.detail_infos[0]
            .device_id,
            "d2",
        )

        paths = [
            request.full_url.removeprefix("http://openrec.test")
            for request, _ in opener.requests
        ]
        self.assertEqual(
            paths,
            [
                "/api/push/item",
                "/api/push/user",
                "/api/push/event",
                "/api/recommend",
                "/api/recommend/item",
                "/api/recommend/user",
            ],
        )
        payload = json.loads(opener.requests[0][0].data)
        self.assertTrue(payload["requestId"])
        self.assertEqual(payload["body"]["cmd"], "INSERT")
        self.assertEqual(payload["body"]["data"][0]["id"], "i1")
        self.assertEqual(payload["body"]["data"][0]["pubTime"], "123")
        self.assertEqual(payload["body"]["data"][0]["extFields"], {"x": 1})
        self.assertEqual(opener.requests[0][1], 2)

    def test_explicit_envelope_and_request_id(self):
        opener = Opener()
        client = RecClient("http://openrec.test", opener=opener)
        request = JsonRequest(
            request_id="trace-42",
            body=ItemRequest(cmd=PushCmd.UPDATE, data=[Item(id="i1")]),
        )
        client.push_items_request(request)
        payload = json.loads(opener.requests[0][0].data)
        self.assertEqual(payload["requestId"], "trace-42")
        self.assertEqual(payload["body"]["cmd"], "UPDATE")

    def test_content_and_event_identity_contract(self):
        opener = Opener()
        client = RecClient("http://openrec.test", opener=opener)
        client.push_items(
            ItemRequest(data=[Item(id="i1", subcategory="science")])
        )
        client.push_events(
            EventRequest(
                data=[
                    Event(
                        user_id="u1",
                        item_id="i1",
                        trace_id="request-1",
                        event_id="action-1",
                        session_id="session-1",
                        request_id="request-1",
                        role="candidate",
                        position=3,
                        content="search text",
                    )
                ]
            )
        )
        item = json.loads(opener.requests[0][0].data)["body"]["data"][0]
        event = json.loads(opener.requests[1][0].data)["body"]["data"][0]
        self.assertEqual(item["subcategory"], "science")
        self.assertEqual(event["eventId"], "action-1")
        self.assertEqual(event["traceId"], "request-1")
        self.assertEqual(event["sessionId"], "session-1")
        self.assertEqual(event["requestId"], "request-1")
        self.assertEqual(event["role"], "candidate")
        self.assertEqual(event["position"], 3)
        self.assertEqual(event["content"], "search text")
        self.assertNotIn("event_id", event)
        result = client.recommend_items(RecommendRequest(debug=True))
        self.assertEqual(result.data.detail_infos[0].subcategory, "science")

        client.push_events(EventRequest(data=[Event(user_id="u1")]))
        legacy = json.loads(opener.requests[-1][0].data)["body"]["data"][0]
        self.assertNotIn("eventId", legacy)

    def test_http_errors_preserve_status_and_close_body(self):
        for status in (400, 429, 503):
            body = Response(b"x" * 4096)

            class ErrorOpener:
                def open(
                    self, request, timeout=None, status=status, body=body
                ):
                    raise HTTPError(request.full_url, status, "bad", {}, body)

            with self.assertRaises(RecClientHttpException) as caught:
                RecClient(
                    "http://openrec.test", opener=ErrorOpener()
                ).push_items(ItemRequest())
            self.assertEqual(caught.exception.status_code, status)
            self.assertEqual(caught.exception.response_body, "x" * 1024)
            self.assertTrue(body.closed)

    def test_shared_recommend_contract(self):
        payload = (
            Path(__file__).parents[2] / "testdata/recommend.json"
        ).read_bytes()

        class FixtureOpener:
            def open(self, request, timeout=None):
                return Response(payload)

        client = RecClient("http://openrec.test", opener=FixtureOpener())
        for method in (
            client.recommend,
            client.recommend_items,
            client.recommend_users,
        ):
            result = method(RecommendRequest(debug=True)).data
            self.assertEqual(result.context.trace_id, "list-42")
            self.assertEqual(result.context.ab_id, "0a1b2c3d")
            self.assertEqual(result.context.group_id, "B")
            self.assertEqual(result.context.graph_version, "g2")
            self.assertEqual(result.recall_diagnostics[0].candidate_count, 12)
            self.assertEqual(result.results[0].recall_fusion_score, 0.9)
            self.assertIsNone(result.results[0].rank_score)
            self.assertEqual(result.detail_infos[0].id, "i1")

    def test_null_response_and_business_errors(self):
        class FixtureOpener:
            def __init__(self, payload):
                self.payload = payload

            def open(self, request, timeout=None):
                return Response(self.payload)

        client = RecClient(
            "http://openrec.test", opener=FixtureOpener(b"null")
        )
        with self.assertRaises(ValueError):
            client.recommend_items(RecommendRequest())
        client = RecClient(
            "http://openrec.test",
            opener=FixtureOpener(
                b'{"code":400,"status":false,"msg":"bad","data":null}'
            ),
        )
        response = client.recommend_items(RecommendRequest())
        self.assertEqual(response.code, 400)
        self.assertFalse(response.status)
        self.assertIsNone(response.data)

    def test_transport_and_json_errors_are_raised(self):
        class TransportOpener:
            def open(self, request, timeout=None):
                raise URLError("offline")

        with self.assertRaises(URLError):
            RecClient(
                "http://openrec.test", opener=TransportOpener()
            ).push_items(ItemRequest())

        class JSONOpener:
            def open(self, request, timeout=None):
                return Response(b"not-json")

        with self.assertRaises(json.JSONDecodeError):
            RecClient("http://openrec.test", opener=JSONOpener()).push_items(
                ItemRequest()
            )


if __name__ == "__main__":
    unittest.main()
