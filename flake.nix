{
  description = "Locked build environment for Opera Omnia Ex Nihilo";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { nixpkgs, ... }: {
    devShells = nixpkgs.lib.genAttrs [ "x86_64-linux" "aarch64-linux" ] (system:
      let
        pkgs = import nixpkgs { inherit system; };
        jdks = with pkgs; [ jdk25 jdk21 jdk17 jdk8 ];
        buildShell = {
          packages = jdks ++ [ pkgs.git ];
          JAVA_HOME = pkgs.jdk25.home;
          OOEN_JDK_PATHS = nixpkgs.lib.concatMapStringsSep "," (jdk: jdk.home) jdks;
          TZ = "UTC";
        };
      in
      {
        default = pkgs.mkShell buildShell;
        lint = pkgs.mkShellNoCC { packages = [ pkgs.detekt ]; };
        clientSmoke = pkgs.mkShell (buildShell // {
          packages = buildShell.packages ++ (with pkgs; [ weston xwayland-run ]);
          LD_LIBRARY_PATH = nixpkgs.lib.makeLibraryPath (with pkgs; [
            libGL libxkbcommon mesa openal udev wayland
          ]);
          LIBGL_DRIVERS_PATH = "${pkgs.mesa}/lib/dri";
          __EGL_VENDOR_LIBRARY_FILENAMES = "${pkgs.mesa}/share/glvnd/egl_vendor.d/50_mesa.json";
          LIBGL_ALWAYS_SOFTWARE = "1";
          ALSOFT_DRIVERS = "null";
        });
      });
  };
}
