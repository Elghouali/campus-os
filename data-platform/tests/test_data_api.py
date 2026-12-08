import unittest
from unittest.mock import patch
import threading
import base64
from urllib.request import Request,urlopen
from urllib.error import HTTPError
import data_api

class MetricsTest(unittest.TestCase):
    def test_nonfinite_is_unknown(self):
        self.assertIsNone(data_api.finite("NaN"))
        self.assertIsNone(data_api.finite("+Inf"))
        self.assertEqual(0,data_api.finite("0"))
    def test_allowlisted_services_only(self):
        payload={"status":"success","data":{"resultType":"vector","result":[{"metric":{"service":"campus"},"value":[1,"1"]},{"metric":{"service":"unknown"},"value":[1,"9"]}]}}
        self.assertEqual({"campus":1},data_api.parse_vector(payload))
    def test_duplicate_series_rejected(self):
        row={"metric":{"service":"campus"},"value":[1,"1"]}
        payload={"status":"success","data":{"resultType":"vector","result":[row,row]}}
        with self.assertRaises(ValueError):data_api.parse_vector(payload)
    def test_malformed_upstream_masks_unknown_values(self):
        with patch("data_api.query",side_effect=IndexError("malformed series")):
            result=data_api.Snapshot("http://test").get()
            self.assertEqual(len(data_api.QUERIES),len(result["unavailable_queries"]))
            self.assertIsNone(result["services"]["campus"]["up"])
    def test_down_target_masks_samples_and_cache(self):
        with patch("data_api.query",side_effect=lambda name,origin:{"campus":0 if name=="up" else 10,"inventory":1}) as q:
            cache=data_api.Snapshot("http://test")
            data=cache.get()
            self.assertIsNone(data["services"]["campus"]["heap"])
            self.assertEqual(1,data["services"]["inventory"]["heap"])
            cache.get()
            self.assertEqual(len(data_api.QUERIES),q.call_count)
    def test_unknown_query_rejected(self):
        with self.assertRaises(ValueError):data_api.query("arbitrary","http://test")
    def test_http_auth_and_allowlist(self):
        with patch("data_api.query",return_value={"campus":1,"inventory":1}):
            server=data_api.Server(("127.0.0.1",0),data_api.Handler,"test-password",data_api.Snapshot("http://test"))
            thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
            base=f"http://127.0.0.1:{server.server_port}"
            token=base64.b64encode(b"data-admin:test-password").decode()
            try:
                with self.assertRaises(HTTPError) as error:urlopen(base+"/api/overview")
                self.assertEqual(401,error.exception.code)
                with urlopen(Request(base+"/api/overview",headers={"Authorization":"Basic "+token})) as response:
                    self.assertEqual(200,response.status)
                    self.assertEqual("no-store",response.headers["Cache-Control"])
                with self.assertRaises(HTTPError) as error:urlopen(Request(base+"/api/overview?query=up",headers={"Authorization":"Basic "+token}))
                self.assertEqual(404,error.exception.code)
            finally:server.shutdown();server.server_close();thread.join()
