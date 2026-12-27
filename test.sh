#!/bin/bash
# Unit tests for the weekly summary's counting (plain Java, no phone needed).
set -e; cd "$(dirname "$0")"
export PATH=$HOME/.local/opt/jdk-17.0.21.1+2/bin:$PATH; O=$(mktemp -d); trap 'rm -r "$O"' EXIT
javac -d "$O" src/dev/rotj/modes/DayStats.java src/dev/rotj/modes/Summary.java test/StatsTest.java && java -cp "$O" dev.rotj.modes.StatsTest
