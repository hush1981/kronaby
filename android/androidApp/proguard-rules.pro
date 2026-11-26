# R8 rules for release builds.
#
# The app uses no reflection or kotlinx.serialization models of its own. OkHttp, coroutines,
# AndroidX and Compose ship their own consumer rules, so nothing needs to be kept here yet.
# Enum persistence relies on Enum.name()/valueOf(), which R8 preserves.
#
# If you add reflection, serialization or JNI, add the matching -keep rules below and test
# the minified build (./gradlew :androidApp:assembleRelease) on a phone.
