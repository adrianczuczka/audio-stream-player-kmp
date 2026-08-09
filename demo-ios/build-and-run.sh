#!/usr/bin/env bash
# Builds the DemoShared framework and the SwiftUI demo app, then installs and
# launches it on the currently booted iOS simulator (arm64). No Xcode project
# needed – boot a simulator first, e.g.:
#   xcrun simctl boot "iPhone 17 Pro" && open -a Simulator
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew :demo-shared:linkDebugFrameworkIosSimulatorArm64

FRAMEWORK_DIR=demo-shared/build/bin/iosSimulatorArm64/debugFramework
APP=demo-ios/build/DemoApp.app

mkdir -p "$APP"
xcrun swiftc \
    -parse-as-library \
    -sdk "$(xcrun --sdk iphonesimulator --show-sdk-path)" \
    -target arm64-apple-ios17.0-simulator \
    -F "$FRAMEWORK_DIR" \
    -o "$APP/DemoApp" \
    demo-ios/iosApp/DemoApp.swift
cp demo-ios/iosApp/Info.plist "$APP/"

xcrun simctl install booted "$APP"
xcrun simctl launch booted com.adrianczuczka.audiostreamplayer.demo
