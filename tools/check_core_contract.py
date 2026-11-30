"""Check the compiled candidate AAR's Java/JNI-facing API. Not a native runtime test."""
import sys, zipfile, tempfile, pathlib, subprocess
aar = pathlib.Path(sys.argv[1])
with zipfile.ZipFile(aar) as z, tempfile.TemporaryDirectory() as temp:
    for entry in ("jni/arm64-v8a/libe.so", "jni/arm64-v8a/libhardware_ProcessorInfo.so",
                  "classes.jar", "assets/config/default_config.toml"):
        assert entry in z.namelist(), "Missing AAR entry: " + entry
    jar = pathlib.Path(temp) / "classes.jar"
    jar.write_bytes(z.read("classes.jar"))
    contracts = {
        "xendroid.compose.Emulator": [
            "public static xendroid.compose.Emulator get;",
            "void load_library();", "void setup_context(android.content.Context);",
            "void setup_launch_args(java.lang.String[]);",
            "void setup_uri_info_list_file(java.lang.String);",
            "double average_fps();", "double last_frame_time_ms();"],
        "xendroid.emulator.Emulator": [
            "void setup_game_path(java.lang.String);", "void setup_surface(android.view.Surface);",
            "void change_surface(int, int);", "void boot()", "boolean is_running();",
            "boolean is_paused();", "void pause();", "void resume();",
            "void flush_gpu_caches();", "void key_event(int, boolean, int);"],
        "xendroid.compose.Application": [
            "public static android.content.Context ctx;", "public static java.lang.String gpu_device_name_vk;"],
        "xendroid.hardware.ProcessorInfo": ["java.lang.String gpu_get_physical_device_name_vk();"]
    }
    for cls, required in contracts.items():
        out = subprocess.check_output(["javap", "-public", "-classpath", str(jar), cls], text=True)
        for signature in required:
            assert signature in out, f"{cls}: missing {signature}"
        print("PASS", cls)
print("PASS AAR payload and Java method signatures. JNI behavior, linking and gameplay remain untested.")
