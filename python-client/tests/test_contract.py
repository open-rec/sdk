import io
import json
import unittest
from pathlib import Path

from openrec import (
    Event,
    EventRequest,
    Item,
    ItemRequest,
    JsonRequest,
    RecClient,
    RecommendRequest,
    User,
    UserRequest,
)

FIXTURES = Path(__file__).parents[2] / "testdata"


def fixture(name):
    return (FIXTURES / f"{name}.json").read_bytes()


class Capture:
    def __init__(self, payload):
        self.payload = payload
        self.requests = []

    def open(self, request, timeout=None):
        self.requests.append(json.loads(request.data))
        return io.BytesIO(self.payload)


class ProtocolTest(unittest.TestCase):
    def test_invalid_response_envelopes(self):
        for raw in json.loads(fixture("invalid-response")):
            with self.subTest(raw=raw):
                client = RecClient(
                    "http://example.test", Capture(raw.encode())
                )
                with self.assertRaises(ValueError):
                    client.push_items(ItemRequest())
                with self.assertRaises(ValueError):
                    client.recommend_users(RecommendRequest())

    def test_successful_recommendations_require_results(self):
        empty = Capture(b'{"code":200,"status":true,"data":{"results":[]}}')
        result = RecClient("http://example.test", empty).recommend(
            RecommendRequest()
        )
        self.assertEqual(result.data.results, [])
        for raw in (b"null", b"{}", b'{"results":null}', b'{"results":{}}'):
            client = RecClient(
                "http://example.test",
                Capture(b'{"code":200,"status":true,"data":' + raw + b"}"),
            )
            with self.subTest(raw=raw), self.assertRaises(ValueError):
                client.recommend(RecommendRequest())

    def test_business_error_is_returned(self):
        for raw in (fixture("business-error"), b'{"code":200,"status":false}'):
            client = RecClient("http://example.test", Capture(raw))
            result = client.recommend_items(RecommendRequest())
            self.assertEqual(result.code, json.loads(raw)["code"])
            self.assertFalse(result.status)
            self.assertIsNone(result.data)

    def test_push_requests_and_null_acknowledgements(self):
        capture = Capture(b'{"code":200,"status":true,"data":null}')
        client = RecClient("http://example.test", capture)
        pushes = {
            "item": (
                client.push_items,
                ItemRequest(
                    data=[
                        Item(
                            id="i1",
                            subcategory="science",
                            scene="home",
                            pub_time="1710000000",
                            status=1,
                        )
                    ]
                ),
            ),
            "user": (
                client.push_users,
                UserRequest(
                    data=[
                        User(id="u1", device_id="d1", age=23, tags=["science"])
                    ]
                ),
            ),
            "event": (
                client.push_events,
                EventRequest(
                    data=[
                        Event(
                            event_id="action-1",
                            user_id="u1",
                            item_id="i1",
                            trace_id="list-42",
                            request_id="request-42",
                            position=1,
                            scene="home",
                            type="expose",
                            time="1710000010",
                            is_login=True,
                        )
                    ]
                ),
            ),
        }
        for kind, (method, request) in pushes.items():
            name = f"push-{kind}"
            result = method(request, request_id=name)
            self.assertTrue(result.status)
            self.assertIsNone(result.data)
            self.assertEqual(capture.requests[-1], json.loads(fixture(name)))

    def test_reused_recommendation_and_explicit_id(self):
        capture = Capture(None)
        client = RecClient("http://example.test", capture)
        params = {"targetType": "conflict", "placement": "guess"}
        req = RecommendRequest(params=params, target_type="conflict")
        envelope = JsonRequest(req, "stable")
        for method, target in (
            (client.recommend_users_request, "user"),
            (client.recommend_items_request, "item"),
            (client.recommend_request, "item"),
        ):
            capture.payload = fixture(f"recommend-{target}")
            method(envelope)
            sent = capture.requests[-1]
            self.assertEqual(sent["requestId"], "stable")
            self.assertEqual(sent["body"]["targetType"], target)
            self.assertEqual(
                sent["body"]["params"],
                {"targetType": target, "placement": "guess"},
            )
            self.assertEqual(req.target_type, "conflict")
            self.assertEqual(params["targetType"], "conflict")
        capture.payload = fixture("recommend-user")
        result = client.recommend_users(RecommendRequest()).data
        self.assertEqual(capture.requests[-1]["body"]["targetType"], "user")
        self.assertEqual(result.context.target_type, "user")
        self.assertTrue(result.context.timed_out)
        self.assertTrue(result.context.degraded)
        self.assertEqual(result.detail_infos[0].device_id, "d2")
        self.assertEqual(result.results[0].rank_score, 0)
        self.assertIsNone(result.results[0].recall_score)

    def test_timeout_is_forwarded_without_retry(self):
        calls = []

        class TimeoutOpener:
            def open(self, request, timeout=None):
                calls.append(timeout)
                raise TimeoutError()

        client = RecClient("http://example.test", TimeoutOpener(), timeout=0.5)
        with self.assertRaises(TimeoutError):
            client.push_events(EventRequest())
        self.assertEqual(calls, [0.5])
