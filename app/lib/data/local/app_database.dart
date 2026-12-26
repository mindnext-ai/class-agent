import 'dart:io';

import 'package:drift/drift.dart';
import 'package:drift/native.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';

part 'app_database.g.dart';

class LocalSessions extends Table {
  TextColumn get id => text()();
  TextColumn get courseId => text().nullable()();
  TextColumn get title => text().withDefault(const Constant('未命名课堂'))();
  TextColumn get status => text().withDefault(const Constant('recording'))();
  TextColumn get localAudioPath => text().nullable()();
  BoolColumn get isDemo => boolean().withDefault(const Constant(false))();
  IntColumn get durationMs => integer().withDefault(const Constant(0))();
  DateTimeColumn get recordedAt => dateTime().withDefault(currentDateAndTime)();

  @override
  Set<Column> get primaryKey => {id};
}

class LocalSegments extends Table {
  TextColumn get id => text()();
  TextColumn get sessionId => text()();
  TextColumn get passType => text().withDefault(const Constant('pass1'))();
  IntColumn get startMs => integer()();
  IntColumn get endMs => integer()();
  TextColumn get speakerId => text().nullable()();
  TextColumn get textContent => text()();
  BoolColumn get needsReview => boolean().withDefault(const Constant(false))();
  BoolColumn get isUserEdited => boolean().withDefault(const Constant(false))();
  IntColumn get revision => integer().withDefault(const Constant(1))();

  @override
  Set<Column> get primaryKey => {id};
}

class LocalMarkers extends Table {
  TextColumn get id => text()();
  TextColumn get sessionId => text()();
  TextColumn get segmentId => text().nullable()();
  IntColumn get startMs => integer()();
  IntColumn get endMs => integer()();
  TextColumn get signalType => text()();
  TextColumn get source => text().withDefault(const Constant('manual'))();
  TextColumn get summary => text().withDefault(const Constant(''))();
  BoolColumn get synced => boolean().withDefault(const Constant(false))();

  @override
  Set<Column> get primaryKey => {id};
}

class PendingUploadChunks extends Table {
  IntColumn get id => integer().autoIncrement()();
  TextColumn get sessionId => text()();
  IntColumn get chunkIndex => integer()();
  TextColumn get filePath => text()();
  TextColumn get sha256 => text()();
  BoolColumn get uploaded => boolean().withDefault(const Constant(false))();
}

class PendingMutations extends Table {
  IntColumn get id => integer().autoIncrement()();
  TextColumn get method => text()();
  TextColumn get endpoint => text()();
  TextColumn get bodyJson => text()();
  IntColumn get retryCount => integer().withDefault(const Constant(0))();
  DateTimeColumn get createdAt => dateTime().withDefault(currentDateAndTime)();
}

@DriftDatabase(
  tables: [
    LocalSessions,
    LocalSegments,
    LocalMarkers,
    PendingUploadChunks,
    PendingMutations,
  ],
)
class AppDatabase extends _$AppDatabase {
  AppDatabase() : super(_openConnection());

  @override
  int get schemaVersion => 1;
}

LazyDatabase _openConnection() {
  return LazyDatabase(() async {
    final dir = await getApplicationDocumentsDirectory();
    final file = File(p.join(dir.path, 'class_agent_local.sqlite'));
    return NativeDatabase.createInBackground(file);
  });
}
