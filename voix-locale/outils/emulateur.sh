#!/bin/sh
# Lance les tests instrumentés sur l'émulateur et garde les mesures.
adb logcat -c
gradle --console=plain :voix-locale:connectedDebugAndroidTest 2>&1 | tee -a journal.log
adb logcat -d -s MESURE:I AndroidRuntime:E DEBUG:F TestRunner:E | tee -a journal.log
! grep -q "FAILED" journal.log
