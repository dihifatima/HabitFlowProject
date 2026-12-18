import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/features/admin/data/admin_api.dart';
import 'package:habitflow/features/admin/presentation/admin_accounts_page.dart';

class _FakeAdminApi extends Fake implements AdminApi {
  String? lastStatus;

  @override
  Future<List<AdminAccount>> clients({
    String search = '',
    String? status,
  }) async {
    lastStatus = status;
    return [
      AdminAccount.fromJson({
        'id': 1,
        'firstname': 'Sara',
        'lastname': 'Harib',
        'email': 'sara@gmail.com',
        'status': 'ACTIVE',
        'roles': ['CLIENT'],
      }),
    ];
  }
}

void main() {
  testWidgets('lists accounts and applies the status filter', (tester) async {
    tester.view.physicalSize = const Size(412, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final api = _FakeAdminApi();

    await tester.pumpWidget(
      ProviderScope(
        overrides: [adminApiProvider.overrideWithValue(api)],
        child: const MaterialApp(home: AdminAccountsPage()),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Sara Harib'), findsOneWidget);
    await tester.tap(find.text('Actifs'));
    await tester.pumpAndSettle();
    expect(api.lastStatus, 'ACTIVE');
  });
}
