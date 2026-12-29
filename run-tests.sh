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
  tests/LogicTest.java tests/UpdateLogicTest.java tests/ReworkTest.java \
  tests/FixTest.java tests/PolishTest.java tests/Fix121Test.java tests/V130Test.java tests/GhostTest.java tests/FilesUpdateTest.java tests/Update133Test.java tests/Files134Test.java tests/Compress134Test.java tests/Feed135Test.java tests/Polish136Test.java tests/TopAudit140Test.java tests/Fix150ATest.java tests/Fix150BTest.java tests/Fix150CTest.java \
  tests/Ui151Test.java tests/Update152Test.java tests/Ui153Test.java tests/Ultimate160Test.java tests/Master161Test.java tests/Audit162Test.java tests/Ui171Test.java tests/Ui172Test.java tests/Ui173Test.java tests/Ui174Test.java
java -cp build/test-classes com.zyro.compress.LogicTest
java -cp build/test-classes com.zyro.compress.UpdateLogicTest
java -cp build/test-classes com.zyro.compress.ReworkTest
java -cp build/test-classes com.zyro.compress.FixTest
java -cp build/test-classes com.zyro.compress.PolishTest
java -cp build/test-classes com.zyro.compress.Fix121Test
java -cp build/test-classes com.zyro.compress.V130Test
java -cp build/test-classes com.zyro.compress.GhostTest
java -cp build/test-classes com.zyro.compress.FilesUpdateTest
java -cp build/test-classes com.zyro.compress.Update133Test
java -cp build/test-classes com.zyro.compress.Files134Test
java -cp build/test-classes com.zyro.compress.Compress134Test
java -cp build/test-classes com.zyro.compress.Feed135Test
java -cp build/test-classes com.zyro.compress.Polish136Test
java -cp build/test-classes com.zyro.compress.TopAudit140Test
java -cp build/test-classes com.zyro.compress.Fix150ATest
java -cp build/test-classes com.zyro.compress.Fix150BTest
java -cp build/test-classes com.zyro.compress.Fix150CTest
java -cp build/test-classes com.zyro.compress.Ui151Test
java -cp build/test-classes com.zyro.compress.Update152Test
java -cp build/test-classes com.zyro.compress.Ui153Test
java -cp build/test-classes com.zyro.compress.Ultimate160Test
java -cp build/test-classes com.zyro.compress.Master161Test
java -cp build/test-classes com.zyro.compress.Audit162Test
java -cp build/test-classes com.zyro.compress.Ui171Test
java -cp build/test-classes com.zyro.compress.Ui172Test
java -cp build/test-classes com.zyro.compress.Ui173Test
java -cp build/test-classes com.zyro.compress.Ui174Test
