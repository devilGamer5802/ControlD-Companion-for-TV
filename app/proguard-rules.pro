# Project-specific R8 rules.
#
# The ctrld library (app/libs/ctrld.aar, built with gomobile) ships its own rules that keep the
# `go.*` and `ctrld_library.*` classes its native code calls through JNI, so nothing is needed here
# for it. Everything else the app uses is plain Kotlin/AndroidX that R8 handles on its own.
