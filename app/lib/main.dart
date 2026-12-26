import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:liquid_glass_ui/liquid_glass_ui.dart';

import 'app.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await GlassShaderCache.warmup();
  runApp(
    const ProviderScope(
      child: ClassAgentApp(),
    ),
  );
}
