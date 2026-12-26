import 'package:class_agent_app/app.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('ClassAgentApp smoke test', (WidgetTester tester) async {
    await tester.pumpWidget(
      const ProviderScope(
        child: ClassAgentApp(),
      ),
    );
    await tester.pump();
    expect(find.text('课堂记录'), findsOneWidget);
  });
}
