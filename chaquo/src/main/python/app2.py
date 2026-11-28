import json
import os
from inspect import isawaitable, iscoroutine
from urllib.parse import urlsplit
from urllib.request import url2pathname

from runtime.dialog import DialogAdapter
from runtime.loader import Runtime, SourceNotFoundError, cleanup_failure, raise_failure
from runtime.net import JsAdapter, LocalAdapter, NetAdapter


# 新基类在隔离运行时内的别名模块（seed 载荷）：新基类本体是
# runtime.base_spider，与 runtime.net / runtime.dialog 一样走正常 import
# （打包形态是 app.imy 里的 .pyc，AssetFinder 可正常导入）。它在运行时内
# 必须占用的名字是 base.spider——这个名字在进程级被老路 base/spider.py
# （老基类）占着、直引必错位，所以 seed 进运行时文件表的只是一份别名：
# 运行时内 from base.spider import Spider 命中别名，别名再经正常 import
# 拿到新基类本体，运行时内外是同一个类对象（与老路单基类进程级共享、
# 上游单基类同形态；子类与实例仍逐运行时独立）。
# 旧实现用 open() 读同级 runtime/base_spider.py 的源码字节在设备上必然
# 失败：Chaquopy 只把源码编成 .pyc 打进 app.imy，__file__ 的
# files/chaquopy/AssetFinder/ 前缀是虚拟路径、磁盘上没有这个 .py 文件
# （161 真机实证 FileNotFoundError …/AssetFinder/app/runtime/base_spider.py，
# 桌面回放同错）。
_BUNDLED_BASE_SEED = b'from runtime.base_spider import Spider\n\n__all__ = ["Spider"]\n'


def spider(cache, api, site_key="", net=None):
    runtime = Runtime(cache, api, site_key, lambda url: read_source(url, net, inline=url == api))
    runtime.seed("base/spider.py", _BUNDLED_BASE_SEED)
    return runtime.create()


def read_source(api, net=None, inline=True):
    parsed = urlsplit(api)
    if parsed.scheme in ("http", "https"):
        return read_remote(api, net)
    if parsed.scheme == "file":
        api = url2pathname(parsed.path)
        if parsed.netloc:
            api = f"//{parsed.netloc}{api}"
    if not inline or parsed.scheme == "file" or os.path.isfile(api):
        try:
            with open(api, "rb") as stream:
                return stream.read()
        except FileNotFoundError as error:
            raise SourceNotFoundError(error.errno, error.strerror, error.filename) from error
    return api.encode()


def read_remote(api, net):
    if net is None:
        raise RuntimeError("Remote Python source requires a network owner")
    response = NetAdapter(net).req(api, {"timeout": 10000, "callTimeout": 10000, "buffer": 3})
    if response.get("error"):
        raise RuntimeError(response["error"])
    if response["code"] == 404:
        raise SourceNotFoundError("HTTP 404")
    if not 200 <= response["code"] < 300:
        raise RuntimeError("HTTP " + str(response["code"]))
    return response["content"]


def encode_json(content):
    content = sync_result(content)
    if not isinstance(content, (dict, list)):
        raise TypeError("Spider data must be a dict or list")
    return json.dumps(content, ensure_ascii=False, separators=(",", ":"), allow_nan=False)


def sync_result(value):
    if isawaitable(value):
        if iscoroutine(value):
            value.close()
        raise TypeError("Python spider methods must be synchronous")
    return value


def boolean_result(value):
    value = sync_result(value)
    if not isinstance(value, bool):
        raise TypeError("Spider video checks must return bool")
    return value


def init(ru, extend):
    ru.runtime.prepare(ru)
    sync_result(ru.init(extend))


def bindNet(ru, net, user_agent=None, local=None, streams=None, js=None):
    ru.net = NetAdapter(net, user_agent, streams)
    ru.local = LocalAdapter(local)
    ru.js = JsAdapter(js)
    ru.dialog = DialogAdapter()
    ru.runtime.bind_helpers(ru)


def homeContent(ru, filter):
    return encode_json(ru.homeContent(filter))


def homeVideoContent(ru):
    return encode_json(ru.homeVideoContent())


def categoryContent(ru, tid, pg, filter, extend):
    return encode_json(ru.categoryContent(tid, pg, filter, json.loads(extend)))


def detailContent(ru, array):
    return encode_json(ru.detailContent(json.loads(array)))


def searchContent(ru, key, quick, pg="1"):
    return encode_json(ru.searchContent(key, quick, pg))


def playerContent(ru, flag, id, vipFlags):
    return encode_json(ru.playerContent(flag, id, json.loads(vipFlags)))


def isVideoFormat(ru, url):
    return boolean_result(ru.isVideoFormat(url))


def manualVideoCheck(ru):
    return boolean_result(ru.manualVideoCheck())


def liveContent(ru, url):
    value = ru.liveContent(url)
    return value if isinstance(value, str) else encode_json(value)


def proxy(ru, params):
    value = sync_result(ru.proxy(json.loads(params)))
    if isinstance(value, (list, tuple)) and len(value) > 2 and isinstance(value[2], (bytes, bytearray)):
        from java import jarray, jbyte

        value = list(value)
        value[2] = jarray(jbyte)(value[2])
    return value


def action(ru, action):
    return encode_json(ru.action(action))


def danmaku(ru, id, emitter):
    stop = sync_result(ru.danmaku(id, lambda item: emitter.emit(encode_json(item))))
    if not callable(stop):
        raise TypeError("danmaku must return a stop function")
    return lambda: sync_result(stop())


def destroy(ru):
    failure = None
    try:
        close_dialog(ru)
    except BaseException as error:
        failure = error
    try:
        sync_result(ru.destroy())
    except BaseException as error:
        failure = cleanup_failure(failure, error)
    release(ru, failure)


def release(ru, failure=None):
    try:
        close_dialog(ru)
    except BaseException as error:
        failure = cleanup_failure(failure, error)
    try:
        ru.runtime.close()
    except BaseException as error:
        failure = cleanup_failure(failure, error)
    if failure is not None:
        raise_failure(failure)


def close_dialog(ru):
    dialog = getattr(ru, "dialog", None)
    if dialog is not None:
        dialog.close()
