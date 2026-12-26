import 'package:flutter/services.dart';

/// Platform channel bridge to Kotlin RecordingForegroundService + MediaSessionCompat.
class RecordingNativeBridge {
  const RecordingNativeBridge._();

  static const MethodChannel _methods = MethodChannel('com.classagent.app/recording');
  static const EventChannel _markers = EventChannel('com.classagent.app/markers');

  /// Stream of quick-mark events from lockscreen notification actions or headset media button.
  /// Payload map: `{"signal_type": "important" | "confused", "source": "notification" | "headset", "timestamp_ms": int}`.
  static Stream<Map<String, dynamic>> get markerEvents {
    return _markers.receiveBroadcastStream().map((event) {
      return Map<String, dynamic>.from(event as Map);
    });
  }

  static Future<void> startForegroundRecording({required String sessionId}) {
    return _methods.invokeMethod<void>('startService', {'sessionId': sessionId});
  }

  static Future<void> stopForegroundRecording() {
    return _methods.invokeMethod<void>('stopService');
  }
}
