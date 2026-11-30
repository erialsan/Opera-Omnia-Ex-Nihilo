{
  description = "Locked build environment for Opera Omnia Ex Nihilo";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { nixpkgs, ... }: {
    devShells = nixpkgs.lib.genAttrs [ "x86_64-linux" "aarch64-linux" ] (system:
      let
        pkgs = import nixpkgs { inherit system; };
        jdks = with pkgs; [ jdk25 jdk21 jdk17 jdk8 ];
      in
      {
        default = pkgs.mkShell {
          packages = jdks ++ [ pkgs.git ];
          JAVA_HOME = pkgs.jdk25.home;
          OOEN_JDK_PATHS = nixpkgs.lib.concatMapStringsSep "," (jdk: jdk.home) jdks;
          TZ = "UTC";
        };
      });
  };
}
