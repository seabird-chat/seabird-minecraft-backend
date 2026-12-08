{
  inputs = {
    nixpkgs.url = "github:nixos/nixpkgs/nixos-unstable";
    flake-parts.url = "github:hercules-ci/flake-parts";
  };

  outputs =
    inputs@{
      nixpkgs,
      flake-parts,
      ...
    }:
    flake-parts.lib.mkFlake { inherit inputs; } {
      systems = nixpkgs.lib.systems.flakeExposed;

      perSystem =
        { pkgs, ... }:
        let
          formatters = [
            pkgs.nixfmt
          ];

          # Gradle runs on JDK 25, which 26.x needs. NeoForge 1.21.1 compiles
          # with a Java 21 toolchain, found through JDK21_HOME.
          jdk21Home = pkgs.jdk21.home;

          packages = [
            pkgs.jdk25
            pkgs.gradle_9
            pkgs.treefmt
          ]
          ++ formatters;
        in
        {
          formatter = pkgs.treefmt.withConfig {
            runtimeInputs = formatters;
            configFile = ./treefmt.toml;
          };

          # Gradle downloads protoc and the gRPC plugin as generic Linux
          # binaries, which only run on NixOS inside an FHS environment.
          devShells.default =
            if pkgs.stdenv.isLinux then
              (pkgs.buildFHSEnv {
                name = "seabird-minecraft-backend";
                targetPkgs = _: packages ++ [ pkgs.stdenv.cc.cc.lib ];
                profile = "export JDK21_HOME=${jdk21Home}";
              }).env
            else
              pkgs.mkShell {
                inherit packages;
                JDK21_HOME = jdk21Home;
              };
        };
    };
}
