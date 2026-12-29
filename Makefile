APP_ID := io.github.serabin1.tydl
GRADLE := ./gradlew
ADB := $(shell command -v adb 2>/dev/null || echo $(HOME)/Android/Sdk/platform-tools/adb)

.PHONY: help test arch verify ktlint format detekt android-lint lint detekt-baseline build install run release logs hooks clean

help:
	@echo "make test              run the JVM unit tests (no phone needed)"
	@echo "make arch              run only the architecture test (domain purity)"
	@echo "make verify            run all lints plus the unit tests"
	@echo "make ktlint            check Kotlin formatting (ktlint)"
	@echo "make format            auto-fix Kotlin formatting (ktlintFormat)"
	@echo "make detekt            run detekt (config/detekt/detekt.yml)"
	@echo "make android-lint      run Android lint (warnings are errors)"
	@echo "make lint              run ktlint + detekt + Android lint"
	@echo "make detekt-baseline   regenerate config/detekt/baseline.xml"
	@echo "make build             build the debug APK"
	@echo "make install           build and install the debug APK on the connected phone"
	@echo "make run               install and launch Tydl"
	@echo "make logs              follow only Tydl's log output"
	@echo "make release           build the release APK (debug-signed locally; CI uses the release key)"
	@echo "make hooks             install the repo's git hooks (lint pre-commit, verify pre-push)"
	@echo "make clean             delete build outputs"

test:
	$(GRADLE) :app:testDebugUnitTest

arch:
	$(GRADLE) :app:testDebugUnitTest --tests '*ArchitectureTest'

verify:
	$(GRADLE) :app:ktlintCheck :app:detekt :app:lintDebug :app:testDebugUnitTest

ktlint:
	$(GRADLE) :app:ktlintCheck

format:
	$(GRADLE) :app:ktlintFormat

detekt:
	$(GRADLE) :app:detekt

android-lint:
	$(GRADLE) :app:lintDebug

lint:
	$(GRADLE) :app:ktlintCheck :app:detekt :app:lintDebug

detekt-baseline:
	$(GRADLE) :app:detektBaseline

build:
	$(GRADLE) :app:assembleDebug
	@echo "APK: app/build/outputs/apk/debug/app-debug.apk"

install:
	$(GRADLE) :app:installDebug

run: install
	$(ADB) shell am start -n $(APP_ID)/.ui.MainActivity

logs:
	$(ADB) logcat --pid=$$($(ADB) shell pidof -s $(APP_ID))

release:
	$(GRADLE) :app:assembleRelease
	@echo "APK: app/build/outputs/apk/release/app-release.apk (debug-signed locally)"

hooks:
	git config core.hooksPath .githooks

clean:
	$(GRADLE) clean
