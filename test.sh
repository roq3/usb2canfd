#!/bin/bash

# USB2CANFD Library - Test Script
# Skrypt do uruchamiania testów jednostkowych

set -e  # Zatrzymaj na pierwszym błędzie

# Ustaw Java 17 dla kompatybilności
export JAVA_HOME=/Users/roque/Library/Java/JavaVirtualMachines/corretto-17.0.13/Contents/Home
export PATH=$JAVA_HOME/bin:$PATH

echo "🧪 USB2CANFD Library - Test Suite"
echo "=================================="
echo ""

# Sprawdź czy jesteśmy w dobrym katalogu
if [ ! -f "build.gradle.kts" ]; then
    echo "❌ Błąd: Skrypt musi być uruchomiony z katalogu głównego projektu usb2canfd"
    exit 1
fi

# Sprawdź dostępność Java
if ! command -v java &> /dev/null; then
    echo "❌ Java nie jest zainstalowana lub nie jest w PATH"
    exit 1
fi

JAVA_VERSION=$(java -version 2>&1 | head -n 1 | cut -d'"' -f2 | cut -d'.' -f1)
echo "📋 Wersja Java: $JAVA_VERSION"

if [ "$JAVA_VERSION" -lt 17 ]; then
    echo "⚠️  Ostrzeżenie: Zalecana jest Java 17+, obecna wersja: $JAVA_VERSION"
fi

echo ""
echo "🔧 Przygotowanie środowiska..."

# Upewnij się, że gradlew jest wykonywalny
chmod +x ./gradlew

echo ""
echo "🧹 Czyszczenie poprzednich buildów..."
./gradlew clean --console=plain

echo ""
echo "🏗️  Budowanie projektu..."
./gradlew assemble --console=plain

echo ""
echo "🧪 Uruchamianie testów jednostkowych..."
./gradlew test --console=plain

EXIT_CODE=$?

echo ""
if [ $EXIT_CODE -eq 0 ]; then
    echo "✅ Wszystkie testy przeszły pomyślnie!"
    echo ""
    echo "📊 Raporty testów:"
    echo "   📄 HTML: build/reports/tests/testDebugUnitTest/index.html"
    echo "   📄 XML:  build/reports/tests/testDebugUnitTest/"
    echo ""
    echo "📈 Statystyki pokrycia:"
    echo "   (jeśli włączone: build/reports/jacoco/)"
    echo ""
else
    echo "❌ Niektóre testy nie przeszły (kod wyjścia: $EXIT_CODE)"
    echo ""
    echo "🔍 Szczegóły błędów:"
    echo "   📄 build/reports/tests/testDebugUnitTest/index.html"
    echo ""
    echo "💡 Wskazówki:"
    echo "   - Sprawdź logi: ./gradlew test --info"
    echo "   - Debuguj konkretny test: ./gradlew test --tests '*Test.testMethod'"
    echo ""
fi

exit $EXIT_CODE