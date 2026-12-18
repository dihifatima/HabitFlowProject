import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/features/progress/data/progress_api.dart';
import 'package:habitflow/features/progress/presentation/stats_page.dart';

class _FakeApi extends Fake implements ProgressApi {
  @override
  Future<Dashboard> dashboard(String period) async => Dashboard({
    'from': '2026-11-16',
    'to': '2026-11-22',
    'rate': 80,
    'successful': 12,
    'eligible': 15,
    'missed': 3,
    'totalRecords': 21,
    'bars': [
      {
        'label': 'Lun',
        'from': '2026-11-16',
        'to': '2026-11-16',
        'rate': 100,
        'successful': 3,
        'eligible': 3,
      },
      {
        'label': 'Mar',
        'from': '2026-11-17',
        'to': '2026-11-17',
        'rate': null,
        'successful': 0,
        'eligible': 0,
      },
    ],
    'habits': [
      {
        'id': '1',
        'title': 'Boire de l’eau',
        'unit': 'L',
        'frequency': 'DAILY',
        'target': 2,
        'sum': 1.5,
        'percent': 75,
        'status': 'IN_PROGRESS',
      },
    ],
    'streaks': [],
    'bestCurrent': null,
    'newBadges': [],
  });
}

void main() {
  testWidgets('shows the rate, the progress bar and a dash for empty bars', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(412, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      ProviderScope(
        overrides: [progressApiProvider.overrideWithValue(_FakeApi())],
        child: const MaterialApp(home: StatsPage()),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('80 %'), findsOneWidget);
    expect(find.text('12 / 15 périodes réussies'), findsOneWidget);
    expect(find.text('À poursuivre'), findsOneWidget);
    expect(find.text('1,5 / 2 L · 75 %'), findsOneWidget);
  });
}
