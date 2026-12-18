import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../data/admin_api.dart';
import 'admin_ui.dart';

class AdminRolesPage extends ConsumerWidget {
  const AdminRolesPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return AdminScaffold(
      index: 1,
      backTo: '/admin/comptes',
      title: 'Rôles',
      subtitle: 'Rôles disponibles et permissions',
      children: ref
          .watch(adminRolesProvider)
          .when(
            loading: () => const [LoadingView()],
            error: (e, _) => [
              SizedBox(
                height: 240,
                child: ErrorView(
                  e,
                  onRetry: () => ref.invalidate(adminRolesProvider),
                ),
              ),
            ],
            data: (roles) => [
              for (final r in roles)
                Container(
                  margin: const EdgeInsets.only(bottom: 12),
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: Colors.white,
                    border: Border.all(color: line),
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Expanded(
                            child: Text(
                              r.name,
                              style: const TextStyle(
                                fontSize: 17,
                                fontWeight: FontWeight.w800,
                                color: ink,
                              ),
                            ),
                          ),
                          Text(
                            '${r.userCount} compte(s)',
                            style: const TextStyle(fontSize: 12, color: muted),
                          ),
                        ],
                      ),
                      const SizedBox(height: 4),
                      Text(r.description, style: const TextStyle(color: muted)),
                      const SizedBox(height: 10),
                      for (final p in r.permissions)
                        Padding(
                          padding: const EdgeInsets.only(bottom: 4),
                          child: Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const Icon(Icons.check, size: 16, color: action),
                              const SizedBox(width: 8),
                              Expanded(child: Text(p)),
                            ],
                          ),
                        ),
                    ],
                  ),
                ),
            ],
          ),
    );
  }
}
