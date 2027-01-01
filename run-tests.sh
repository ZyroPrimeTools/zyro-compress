#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk}"
export PATH="$JAVA_HOME/bin:$PATH"
rm -rf build/test-classes && mkdir -p build/test-classes
javac -encoding UTF-8 -d build/test-classes \
  app/src/main/java/com/zyro/compress/Logic.java \
  app/src/main/java/com/zyro/compress/UpdateLogic.java \
  app/src/main/java/com/zyro/compress/GifEncoder.java \
  app/src/main/java/com/zyro/compress/ToolRegistry.java \
  app/src/main/java/com/zyro/compress/ToolEngine.java \
  app/src/main/java/com/zyro/compress/JobQueue.java \
  app/src/main/java/com/zyro/compress/ToolError.java \
  app/src/main/java/com/zyro/compress/BatchEngine.java \
  app/src/main/java/com/zyro/compress/BatchAudioEngine.java \
  app/src/main/java/com/zyro/compress/CoverTagFormat.java \
  app/src/main/java/com/zyro/compress/PresetStore.java app/src/main/java/com/zyro/compress/ActivityRepository.java \
  tests/LogicTest.java tests/UpdateLogicTest.java tests/ReworkTest.java \
  tests/FixTest.java tests/PolishTest.java tests/Fix121Test.java tests/V130Test.java tests/GhostTest.java tests/FilesUpdateTest.java tests/Update133Test.java tests/Files134Test.java tests/Compress134Test.java tests/Feed135Test.java tests/Polish136Test.java tests/TopAudit140Test.java tests/Fix150ATest.java tests/Fix150BTest.java tests/Fix150CTest.java \
  tests/Ui151Test.java tests/Update152Test.java tests/Ui153Test.java tests/Ultimate160Test.java tests/Master161Test.java tests/Audit162Test.java tests/Ui171Test.java tests/Ui172Test.java tests/Ui173Test.java tests/Ui174Test.java tests/Ui175Test.java tests/Ui180Test.java tests/Ui181Test.java tests/Ui182Test.java tests/Ui183Test.java tests/Ui184Test.java tests/Ui185Test.java tests/Ui186Test.java tests/Ui187Test.java tests/Ui188Test.java tests/Ui189Test.java tests/Ui190Test.java tests/Ui191Test.java tests/Ui192Test.java tests/DialogFixTest.java tests/Ui193Test.java tests/P1Fix194Test.java tests/Polish195Test.java tests/AudioTools196Test.java tests/Ui197Test.java tests/Ui198Test.java tests/Ui199Test.java tests/Ui1100Test.java tests/Ui1101Test.java tests/Ui1110Test.java tests/Ui1111Test.java tests/Ui1112Test.java tests/Ui1113Test.java tests/Ui1114Test.java tests/Ui1115Test.java tests/Ui1116Test.java tests/Ui1117Test.java tests/Ui1118Test.java tests/Ui1119Test.java tests/Ui1120Test.java tests/Ui1121Test.java tests/Ui1122Test.java tests/Ui1123Test.java tests/Ui1124Test.java tests/Ui1125Test.java tests/Ui1126Test.java tests/Ui1127Test.java tests/Ui1128Test.java tests/Ui1129Test.java tests/Ui1130Test.java tests/Ui1131Test.java tests/Ui1132Test.java tests/Ui1133Test.java tests/Ui1134Test.java tests/Ui1135Test.java tests/Ui1136Test.java tests/Ui1137Test.java tests/Ui1138Test.java tests/Ui1139Test.java tests/Ui1140Test.java tests/Ui1141Test.java tests/Ui1142Test.java tests/Ui1143Test.java tests/Ui1144Test.java tests/Ui1145Test.java tests/Ui1146Test.java tests/Ui1147Test.java tests/Ui1148Test.java tests/Ui1149Test.java tests/Ui11410Test.java tests/Ui11411Test.java tests/Ui11412Test.java tests/Ui11413Test.java tests/Ui11414Test.java tests/Ui11415Test.java tests/Ui11416Test.java tests/Ui11417Test.java tests/Ui11418Test.java tests/Ui11419Test.java tests/Ui11420Test.java tests/Ui11421Test.java tests/Ui11422Test.java tests/Ui11423Test.java tests/Ui11424Test.java tests/Ui11425Test.java tests/Ui11426Test.java tests/Ui11427Test.java tests/Ui11428Test.java tests/Ui11429Test.java tests/Ui11430Test.java tests/Ui11431Test.java tests/Ui11432Test.java tests/Ui11433Test.java tests/Ui11434Test.java tests/Ui11435Test.java tests/Ui11436Test.java tests/Ui11437Test.java tests/Ui11438Test.java tests/Ui11439Test.java tests/Ui11440Test.java tests/Ui11441Test.java tests/Ui11442Test.java tests/Ui11443Test.java tests/Step28Test.java tests/Step29Test.java tests/Step30Test.java tests/Step31Test.java tests/Step01Test.java tests/Step02Test.java tests/Step03Test.java tests/Step04Test.java tests/Step05Test.java tests/Step06Test.java tests/Step07Test.java tests/Step08Test.java tests/Step09Test.java tests/Step10Test.java tests/Step11Test.java tests/Step12Test.java tests/Step13Test.java tests/Step14Test.java tests/Step15Test.java tests/Step16Test.java tests/Step17Test.java tests/Step18Test.java tests/Step19Test.java tests/Step20Test.java tests/Step21Test.java tests/Step22Test.java tests/Step23Test.java tests/Step24Test.java tests/Step25Test.java tests/Step26Test.java tests/Step27Test.java tests/FinalAuditTest.java tests/Tool01A1Test.java
# D-13: compile EVERY main source file against android.jar and
# the real dependency jars, not only the pure-logic three.
# String-matching tests cannot hide a broken Android-bound file.
ANDROID_JAR=""
for cand in "$ANDROID_HOME" "$ANDROID_SDK_ROOT" \
        "$HOME/workspace/tools/android-sdk"; do
  if [ -n "$cand" ] && \
      [ -f "$cand/platforms/android-36/android.jar" ]; then
    ANDROID_JAR="$cand/platforms/android-36/android.jar"
    break
  fi
done
if [ -z "$ANDROID_JAR" ]; then
  echo "FAIL: android.jar (API 36) not found; full-source" \
    "compile check cannot run." >&2
  exit 1
fi
ls deps/*.aar >/dev/null 2>&1 || {
  echo "FAIL: deps/ missing; run: python3 tools/fetch_deps.py" >&2
  exit 1
}
rm -rf build/test-deps build/full-classes
mkdir -p build/test-deps build/full-classes
FULL_CP="$ANDROID_JAR"
for aar in deps/*.aar; do
  name="$(basename "$aar" .aar)"
  mkdir -p "build/test-deps/$name"
  (cd "build/test-deps/$name" && unzip -qo "$OLDPWD/$aar" \
      classes.jar 2>/dev/null || true)
  [ -f "build/test-deps/$name/classes.jar" ] && \
    FULL_CP="$FULL_CP:build/test-deps/$name/classes.jar"
done
for jar in deps/*.jar; do FULL_CP="$FULL_CP:$jar"; done
find app/src/main/java -name '*.java' > build/full-sources.txt
echo "Compiling $(wc -l < build/full-sources.txt) main sources..."
javac -encoding UTF-8 --release 11 -nowarn -classpath "$FULL_CP" \
  -d build/full-classes @build/full-sources.txt
echo "Full-source compile: PASS"
FAILED=""
PASSED=0
for cls in LogicTest UpdateLogicTest ReworkTest FixTest PolishTest Fix121Test V130Test GhostTest FilesUpdateTest Update133Test Files134Test Compress134Test Feed135Test Polish136Test TopAudit140Test Fix150ATest Fix150BTest Fix150CTest Ui151Test Update152Test Ui153Test Ultimate160Test Master161Test Audit162Test Ui171Test Ui172Test Ui173Test Ui174Test Ui175Test Ui180Test Ui181Test Ui182Test Ui183Test Ui184Test Ui185Test Ui186Test Ui187Test Ui188Test Ui189Test Ui190Test Ui191Test Ui192Test DialogFixTest Ui193Test P1Fix194Test Polish195Test AudioTools196Test Ui197Test Ui198Test Ui199Test Ui1100Test Ui1101Test Ui1110Test Ui1111Test Ui1112Test Ui1113Test Ui1114Test Ui1115Test Ui1116Test Ui1117Test Ui1118Test Ui1119Test Ui1120Test Ui1121Test Ui1122Test Ui1123Test Ui1124Test Ui1125Test Ui1126Test Ui1127Test Ui1128Test Ui1129Test Ui1130Test Ui1131Test Ui1132Test Ui1133Test Ui1134Test Ui1135Test Ui1136Test Ui1137Test Ui1138Test Ui1139Test Ui1140Test Ui1141Test Ui1142Test Ui1143Test Ui1144Test Ui1145Test Ui1146Test Ui1147Test Ui1148Test Ui1149Test Ui11410Test Ui11411Test Ui11412Test Ui11413Test Ui11414Test Ui11415Test Ui11416Test Ui11417Test Ui11418Test Ui11419Test Ui11420Test Ui11421Test Ui11422Test Ui11423Test Ui11424Test Ui11425Test Ui11426Test Ui11427Test Ui11428Test Ui11429Test Ui11430Test Ui11431Test Ui11432Test Ui11433Test Ui11434Test Ui11435Test Ui11436Test Ui11437Test Ui11438Test Ui11439Test Ui11440Test Ui11441Test Ui11442Test Ui11443Test Step28Test Step29Test Step30Test Step31Test Step01Test Step02Test Step03Test Step04Test Step05Test Step06Test Step07Test Step08Test Step09Test Step10Test Step11Test Step12Test Step13Test Step14Test Step15Test Step16Test Step17Test Step18Test Step19Test Step20Test Step21Test Step22Test Step23Test Step24Test Step25Test Step26Test Step27Test FinalAuditTest Tool01A1Test; do
  if java -cp build/test-classes "com.zyro.compress.$cls"; then
    PASSED=$((PASSED+1))
  else
    FAILED="$FAILED $cls"
  fi
done
echo "Suite summary: $PASSED classes passed, failed:${FAILED:- none}"
if [ -n "$FAILED" ]; then exit 1; fi
