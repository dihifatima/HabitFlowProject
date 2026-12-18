import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../data/admin_api.dart';
import 'admin_ui.dart';

const _sage = Color(0xFFDCEEE3);
const _sageInk = Color(0xFF2F6B4F);
const _sky = Color(0xFFA9C9D1);

BoxDecoration _card() => BoxDecoration(
  color: Colors.white,
  borderRadius: BorderRadius.circular(18),
  border: Border.all(color: line),
  boxShadow: const [
    BoxShadow(color: Color(0x0F152C36), blurRadius: 16, offset: Offset(0, 6)),
  ],
);

class AdminDashboardPage extends ConsumerWidget {
  const AdminDashboardPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return AdminScaffold(
      index: 0,
      title: 'Tableau de bord',
      subtitle: 'Vue d’ensemble de la plateforme',
      children: ref
          .watch(adminStatsProvider)
          .when(
            loading: () => const [LoadingView()],
            error: (e, _) => [
              SizedBox(
                height: 240,
                child: ErrorView(
                  e,
                  onRetry: () => ref.invalidate(adminStatsProvider),
                ),
              ),
            ],
            data: (s) {
              final share = s.totalUsers == 0
                  ? 0
                  : (100 * s.activeUsers / s.totalUsers).round();
              return [
                _Hero(s),
                const SizedBox(height: 16),
                _pair(
                  _Tile(
                    Icons.verified_user_outlined,
                    'Comptes actifs',
                    s.activeUsers,
                    chip: '$share %',
                  ),
                  _Tile(
                    Icons.person_off_outlined,
                    'Comptes désactivés',
                    s.inactiveUsers,
                  ),
                ),
                const SizedBox(height: 12),
                _pair(
                  _Tile(
                    Icons.trending_up,
                    'Inscriptions · 7 jours',
                    s.newLast7Days,
                  ),
                  _Tile(
                    Icons.calendar_month_outlined,
                    'Inscriptions · 30 jours',
                    s.newLast30Days,
                  ),
                ),
                const SizedBox(height: 12),
                _Wide(
                  Icons.category_outlined,
                  'Catégories communes',
                  s.commonCategories,
                ),
                const SizedBox(height: 24),
                const _Section('Répartition des comptes'),
                _Distribution(active: s.activeUsers, inactive: s.inactiveUsers),
                const SizedBox(height: 24),
                const _Section('Inscriptions des 7 derniers jours'),
                _Chart(s.daily),
                const SizedBox(height: 24),
                OutlinedButton.icon(
                  onPressed: () => ref.invalidate(adminStatsProvider),
                  icon: const Icon(Icons.refresh),
                  label: const Text('Actualiser'),
                ),
              ];
            },
          ),
    );
  }

  Widget _pair(Widget a, Widget b) => IntrinsicHeight(
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(child: a),
        const SizedBox(width: 12),
        Expanded(child: b),
      ],
    ),
  );
}

class _Section extends StatelessWidget {
  const _Section(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: 12),
    child: Text(
      text,
      style: const TextStyle(
        fontSize: 17,
        fontWeight: FontWeight.w800,
        color: ink,
      ),
    ),
  );
}

class _Count extends StatelessWidget {
  const _Count(this.value, this.style);

  final int value;
  final TextStyle style;

  @override
  Widget build(BuildContext context) => TweenAnimationBuilder<int>(
    tween: IntTween(begin: 0, end: value),
    duration: const Duration(milliseconds: 900),
    curve: Curves.easeOutCubic,
    builder: (_, v, _) => Text('$v', style: style),
  );
}

class _Hero extends StatelessWidget {
  const _Hero(this.s);

  final AdminStats s;

  @override
  Widget build(BuildContext context) {
    final fraction = s.totalUsers == 0 ? 0.0 : s.activeUsers / s.totalUsers;
    return ClipRRect(
      borderRadius: BorderRadius.circular(26),
      child: CustomPaint(
        painter: _WavePainter(),
        child: Container(
          padding: const EdgeInsets.all(22),
          decoration: const BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
              colors: [Color(0xFF1B4A5E), action, ink],
            ),
          ),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'COMPTES UTILISATEURS',
                      style: TextStyle(
                        fontSize: 11,
                        letterSpacing: 1.3,
                        fontWeight: FontWeight.w700,
                        color: Colors.white.withValues(alpha: .7),
                      ),
                    ),
                    const SizedBox(height: 6),
                    _Count(
                      s.totalUsers,
                      const TextStyle(
                        fontSize: 56,
                        fontFamily: 'serif',
                        color: Colors.white,
                        height: 1.05,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      '${s.activeUsers} actifs · ${s.inactiveUsers} désactivés',
                      style: TextStyle(
                        color: Colors.white.withValues(alpha: .8),
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 12),
              TweenAnimationBuilder<double>(
                tween: Tween(begin: 0, end: fraction),
                duration: const Duration(milliseconds: 1000),
                curve: Curves.easeOutCubic,
                builder: (_, t, _) => SizedBox(
                  width: 92,
                  height: 92,
                  child: CustomPaint(
                    painter: _RingPainter(t),
                    child: Center(
                      child: Text(
                        '${(t * 100).round()} %',
                        style: const TextStyle(
                          fontSize: 22,
                          fontFamily: 'serif',
                          color: Colors.white,
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _WavePainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.2
      ..color = Colors.white.withValues(alpha: .07);
    for (var i = 0; i < 6; i++) {
      final base = size.height * (.15 + .14 * i);
      final path = Path()..moveTo(0, base);
      for (double x = 0; x <= size.width; x += 4) {
        path.lineTo(
          x,
          base + 10 * math.sin(x / size.width * 2 * math.pi * 1.3 + i * .7),
        );
      }
      canvas.drawPath(path, paint);
    }
  }

  @override
  bool shouldRepaint(_) => false;
}

class _RingPainter extends CustomPainter {
  _RingPainter(this.fraction);

  final double fraction;

  @override
  void paint(Canvas canvas, Size size) {
    final rect = Offset.zero & size;
    final deflated = rect.deflate(6);
    final track = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 8
      ..color = Colors.white.withValues(alpha: .18);
    final arc = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 8
      ..strokeCap = StrokeCap.round
      ..color = _sage;
    canvas.drawArc(deflated, 0, 2 * math.pi, false, track);
    canvas.drawArc(deflated, -math.pi / 2, 2 * math.pi * fraction, false, arc);
  }

  @override
  bool shouldRepaint(_RingPainter old) => old.fraction != fraction;
}

class _Tile extends StatelessWidget {
  const _Tile(this.icon, this.label, this.value, {this.chip});

  final IconData icon;
  final String label;
  final int value;
  final String? chip;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.all(14),
    decoration: _card(),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            _IconBox(icon),
            const Spacer(),
            if (chip != null)
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                decoration: BoxDecoration(
                  color: _sage,
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Text(
                  chip!,
                  style: const TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                    color: _sageInk,
                  ),
                ),
              ),
          ],
        ),
        const SizedBox(height: 14),
        _Count(
          value,
          const TextStyle(fontSize: 34, fontFamily: 'serif', color: ink),
        ),
        const SizedBox(height: 2),
        Text(label, style: const TextStyle(fontSize: 12, color: muted)),
      ],
    ),
  );
}

class _Wide extends StatelessWidget {
  const _Wide(this.icon, this.label, this.value);

  final IconData icon;
  final String label;
  final int value;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.all(14),
    decoration: _card(),
    child: Row(
      children: [
        _IconBox(icon),
        const SizedBox(width: 12),
        Expanded(
          child: Text(
            label,
            style: const TextStyle(fontWeight: FontWeight.w700, color: ink),
          ),
        ),
        _Count(
          value,
          const TextStyle(fontSize: 28, fontFamily: 'serif', color: ink),
        ),
      ],
    ),
  );
}

class _IconBox extends StatelessWidget {
  const _IconBox(this.icon);

  final IconData icon;

  @override
  Widget build(BuildContext context) => Container(
    width: 38,
    height: 38,
    decoration: BoxDecoration(
      color: mist,
      borderRadius: BorderRadius.circular(12),
    ),
    child: Icon(icon, size: 20, color: action),
  );
}

class _Distribution extends StatelessWidget {
  const _Distribution({required this.active, required this.inactive});

  final int active;
  final int inactive;

  @override
  Widget build(BuildContext context) {
    final total = active + inactive;
    final fraction = total == 0 ? 0.0 : active / total;
    Widget legend(Color c, String t) => Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: 10,
          height: 10,
          decoration: BoxDecoration(color: c, shape: BoxShape.circle),
        ),
        const SizedBox(width: 6),
        Text(t, style: const TextStyle(fontSize: 12, color: muted)),
      ],
    );
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: _card(),
      child: Column(
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(8),
            child: TweenAnimationBuilder<double>(
              tween: Tween(begin: 0, end: fraction),
              duration: const Duration(milliseconds: 900),
              curve: Curves.easeOutCubic,
              builder: (_, t, _) => Stack(
                children: [
                  Container(height: 14, color: _sky),
                  FractionallySizedBox(
                    widthFactor: t,
                    child: Container(height: 14, color: action),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 12),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              legend(action, 'Actifs · $active'),
              legend(_sky, 'Désactivés · $inactive'),
            ],
          ),
        ],
      ),
    );
  }
}

class _Chart extends StatelessWidget {
  const _Chart(this.days);

  final List<DailyCount> days;

  @override
  Widget build(BuildContext context) {
    final max = days.fold<int>(1, (m, d) => d.count > m ? d.count : m);
    final total = days.fold<int>(0, (m, d) => m + d.count);
    const letters = ['L', 'M', 'M', 'J', 'V', 'S', 'D'];
    return Container(
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 12),
      decoration: _card(),
      child: Column(
        children: [
          Align(
            alignment: Alignment.centerRight,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              decoration: BoxDecoration(
                color: _sage,
                borderRadius: BorderRadius.circular(12),
              ),
              child: Text(
                'Total · $total',
                style: const TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                  color: _sageInk,
                ),
              ),
            ),
          ),
          const SizedBox(height: 8),
          SizedBox(
            height: 130,
            child: Stack(
              children: [
                Positioned.fill(child: CustomPaint(painter: _GridPainter())),
                Row(
                  children: [
                    for (final (i, d) in days.indexed)
                      Expanded(
                        child: Semantics(
                          label:
                              '${formatDate(d.date)} : ${d.count} inscription(s)',
                          child: ExcludeSemantics(
                            child: _Bar(
                              value: d.count,
                              fraction: d.count / max,
                              highlight: i == days.length - 1,
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ],
            ),
          ),
          const SizedBox(height: 6),
          Row(
            children: [
              for (final d in days)
                Expanded(
                  child: Center(
                    child: Text(
                      letters[d.date.weekday - 1],
                      style: const TextStyle(fontSize: 11, color: muted),
                    ),
                  ),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

class _Bar extends StatelessWidget {
  const _Bar({
    required this.value,
    required this.fraction,
    required this.highlight,
  });

  final int value;
  final double fraction;
  final bool highlight;

  @override
  Widget build(BuildContext context) => TweenAnimationBuilder<double>(
    tween: Tween(begin: 0, end: fraction),
    duration: const Duration(milliseconds: 800),
    curve: Curves.easeOutCubic,
    builder: (_, t, _) => Align(
      alignment: Alignment.bottomCenter,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (highlight)
            Container(
              margin: const EdgeInsets.only(bottom: 4),
              padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
              decoration: BoxDecoration(
                color: ink,
                borderRadius: BorderRadius.circular(8),
              ),
              child: Text(
                '$value',
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                ),
              ),
            )
          else
            Padding(
              padding: const EdgeInsets.only(bottom: 4),
              child: Text(
                '$value',
                style: const TextStyle(fontSize: 11, color: muted),
              ),
            ),
          Container(
            height: 6 + 84 * t,
            margin: const EdgeInsets.symmetric(horizontal: 6),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(8),
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: highlight
                    ? const [action, ink]
                    : const [_sky, Color(0xFFD3E4E8)],
              ),
            ),
          ),
        ],
      ),
    ),
  );
}

class _GridPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = line
      ..strokeWidth = 1;
    for (final f in [0.0, .5, 1.0]) {
      final y = (size.height - 1) * (1 - f);
      for (double x = 0; x < size.width; x += 8) {
        canvas.drawLine(
          Offset(x, y),
          Offset(math.min(x + 4, size.width), y),
          paint,
        );
      }
    }
  }

  @override
  bool shouldRepaint(_) => false;
}
