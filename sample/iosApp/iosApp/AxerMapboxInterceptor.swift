import ComposeApp
import MapboxCommon

final class AxerMapboxInterceptor: HttpServiceInterceptorInterface {
    private let recorder: AxerMapboxRecorder

    init(maxBodySize: Int64 = 5_000_000) {
        recorder = AxerMapboxRecorder(maxBodySize: maxBodySize)
    }

    static func install() {
        HttpServiceFactory.setHttpServiceInterceptorForInterceptor(AxerMapboxInterceptor())
    }

    func onRequest(for request: HttpRequest, continuation: @escaping HttpServiceInterceptorRequestContinuation) {
        recorder.onRequest(method: name(request.method), url: request.url, headers: request.headers, body: request.body)
        continuation(HttpRequestOrResponse.fromHttpRequest(request))
    }

    func onResponse(for response: HttpResponse, continuation: @escaping HttpServiceInterceptorResponseContinuation) {
        let method = name(response.request.method)
        let url = response.request.url
        switch response.result {
        case .success(let data):
            recorder.onResponse(method: method, url: url, status: data.code, headers: data.headers, body: data.data)
        case .failure(let error):
            recorder.onError(method: method, url: url, name: name(error.type), message: error.message)
        }
        continuation(response)
    }

    private func name(_ method: HttpMethod) -> String {
        switch method {
        case .head: return "HEAD"
        case .post: return "POST"
        default: return "GET"
        }
    }

    private func name(_ error: HttpRequestErrorType) -> String {
        switch error {
        case .connectionError: return "CONNECTION_ERROR"
        case .sslError: return "SSL_ERROR"
        case .requestCancelled: return "REQUEST_CANCELLED"
        case .requestTimedOut: return "REQUEST_TIMED_OUT"
        case .rangeError: return "RANGE_ERROR"
        default: return "OTHER_ERROR"
        }
    }
}
