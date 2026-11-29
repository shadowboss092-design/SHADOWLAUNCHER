Place libshadowjvm.so here (the game-engine library). See ../../../../../README.md -> "Game engine".
Required JNI symbols:
  Java_com_shadowlauncher_game_NativeJavaBridge_nativeSetSurface(JNIEnv*, jobject, jobject surface)
  Java_com_shadowlauncher_game_NativeJavaBridge_nativeRun(JNIEnv*, jobject, jstring javaHome, jobjectArray args, jstring workDir, jstring logFile) -> jint
