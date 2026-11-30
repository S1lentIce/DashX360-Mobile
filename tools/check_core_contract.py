"""Fail closed when a candidate changes the host-facing Java or native contract."""
import sys, zipfile, tempfile, pathlib, subprocess, tomllib
aar=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(aar) as z:
    for name in ("jni/arm64-v8a/libe.so","jni/arm64-v8a/libhardware_ProcessorInfo.so","classes.jar","assets/config/default_config.toml"):
        assert name in z.namelist(), "Missing "+name
    cfg=tomllib.loads(z.read("assets/config/default_config.toml").decode("utf-8-sig"))
    for section, keys in {
        "GPU": ["draw_resolution_scale_x","draw_resolution_scale_y","framerate_limit","readback_resolve","store_shaders","guest_display_refresh_cap","vulkan_mid_frame_submission_draws"],
        "Vulkan":["vulkan_async_skip_draws","vulkan_pipeline_creation_threads"],
        "APU":["apu_max_queued_frames"],"Console":["internal_display_resolution"]
    }.items():
        for key in keys:
            assert key in cfg.get(section,{}), f"Missing {section}.{key}"
    with tempfile.TemporaryDirectory() as tmp:
        jar=pathlib.Path(tmp)/"classes.jar"
        jar.write_bytes(z.read("classes.jar"))
        checks={
          "xendroid.compose.Emulator":["load_library()","setup_context(android.content.Context)","setup_launch_args(java.lang.String[])","setup_uri_info_list_file(java.lang.String)","average_fps()","instant_fps()","last_frame_time_ms()","active_title_id()","guest_frame_time_histogram()","active_driver_identity()"],
          "xendroid.emulator.Emulator":["setup_game_path(java.lang.String)","setup_surface(android.view.Surface)","boot()","key_event(int, boolean, int)","is_running()","is_paused()","pause()","resume()","change_surface(int, int)","flush_gpu_caches()"],
          "xendroid.compose.Application":["android.content.Context ctx","java.lang.String gpu_device_name_vk"],
          "xendroid.hardware.ProcessorInfo":["gpu_get_physical_device_name_vk()"]
        }
        for cls,methods in checks.items():
            api=subprocess.check_output(["javap","-classpath",str(jar),cls],text=True)
            for method in methods:
                assert method in api, f"{cls}: missing {method}"
print("Candidate AAR Java/config/payload contract passed; this does NOT validate JNI execution or games.")
