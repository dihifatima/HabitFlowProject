import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../config/app_config.dart';
import 'api_failure.dart';

final appConfigProvider = Provider<AppConfig>(
  (ref) => AppConfig.fromEnvironment(),
);

final apiClientProvider = Provider<ApiClient>((ref) {
  final api = ApiClient(ref.watch(appConfigProvider));
  ref.onDispose(api.close);
  return api;
});

class ApiClient {
  ApiClient(AppConfig config, {HttpClientAdapter? adapter})
    : _dio = Dio(
        BaseOptions(
          baseUrl: config.apiBaseUrl.toString(),
          headers: {'Accept': 'application/json'},
          connectTimeout: const Duration(seconds: 10),
          sendTimeout: const Duration(seconds: 15),
          receiveTimeout: const Duration(seconds: 20),
          followRedirects: false,
        ),
      ) {
    if (adapter != null) _dio.httpClientAdapter = adapter;
  }

  final Dio _dio;

  Future<T> request<T>(
    String method,
    String path, {
    required T Function(Object?) decode,
    Map<String, Object?>? body,
    Map<String, Object?>? query,
    String? accessToken,
    bool plainText = false,
  }) async {
    try {
      // Dio infers responseType from concrete generic types.
      final response = await _dio.request<dynamic>(
        path,
        data: body,
        queryParameters: query,
        options: Options(
          method: method,
          responseType: plainText ? ResponseType.plain : ResponseType.json,
          headers: {
            if (accessToken != null) 'Authorization': 'Bearer $accessToken',
            if (plainText) 'Accept': 'text/plain, application/json',
          },
        ),
      );
      return decode(response.data);
    } on DioException catch (error) {
      throw ApiFailure.fromDio(error);
    } on FormatException {
      throw ApiFailure.unexpectedResponse;
    } on TypeError {
      throw ApiFailure.unexpectedResponse;
    }
  }

  void close() => _dio.close(force: true);
}
