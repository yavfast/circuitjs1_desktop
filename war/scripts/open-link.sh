#!/bin/sh
# [SP_PLT_02_09] open-link.sh <program> [<application folder>] [<link or file>]
# Starts the program with a link. A second start with more than about 32 KB of arguments makes
# NW.js kill the running program, so a longer link is replaced by one the program explains.
for argument do
    shift
    [ ${#argument} -le 30000 ] || argument=circuitjs1://too-long
    set -- "$@" "$argument"
done
exec "$@"
