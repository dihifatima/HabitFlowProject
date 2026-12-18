import 'dart:io';

import 'package:integration_test/integration_test_driver_extended.dart';

Future<void> main() {
  final directory = Platform.environment['HABITFLOW_SCREENSHOTS'];
  return integrationDriver(
    onScreenshot: (name, bytes, [arguments]) async {
      if (directory == null) return true;
      await Directory(directory).create(recursive: true);
      final file = File('$directory${Platform.pathSeparator}$name.png');
      await file.writeAsBytes(bytes);
      return true;
    },
  );
}
