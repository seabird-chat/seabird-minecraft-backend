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

          packages = [
            pkgs.jdk17
            pkgs.gradle_8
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
              }).env
            else
              pkgs.mkShell { inherit packages; };
        };
    };
}
