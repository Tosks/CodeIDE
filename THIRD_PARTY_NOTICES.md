# Third-party notices

## Sora Editor

- Project: https://github.com/Rosemoe/sora-editor
- Maven modules: `io.github.rosemoe:editor`, `io.github.rosemoe:language-textmate`
- License: LGPL-2.1. Review the upstream license when redistributing modified library code.

## Visual Studio Code language and theme resources

The following C/C++ grammar resources are from microsoft/vscode:

- `extensions/cpp/syntaxes/c.tmLanguage.json`
- `extensions/cpp/syntaxes/cpp.tmLanguage.json`

The Dark+ theme in this project is a compact, strict-JSON adaptation using Visual Studio Code color values.

Project: https://github.com/microsoft/vscode

VS Code source resources are distributed under the MIT License. The license text is available at:
https://github.com/microsoft/vscode/blob/main/LICENSE.txt

## AndroidX DocumentFile

Distributed under the Apache License 2.0.

## XZ for Java

- Project: https://tukaani.org/xz/java.html
- Artifact: `app/libs/xz-1.9.jar` (org.tukaani:xz 1.9)
- License: Public Domain. Used to decode `data.tar.xz` inside downloaded `.deb` packages.

## Termux packages

Code IDE downloads official Termux binary packages (clang, lld, libc++, ndk-sysroot, libllvm and their
dependencies) at the user's request, from the mirror the user selects:

- 清华 TUNA: https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main
- 中科大 USTC: https://mirrors.ustc.edu.cn/termux/apt/termux-main
- 北外 BFSU: https://mirrors.bfsu.edu.cn/termux/apt/termux-main
- Termux 官方: https://packages.termux.dev/apt/termux-main

The packages are not bundled with the APK; they are fetched and unpacked into the app's private storage
only after the user taps the install button. Each package keeps its own upstream license (LLVM/clang under
Apache-2.0 with LLVM exceptions, GNU binutils/lld under their respective licenses, libc++ under Apache-2.0
with LLVM exceptions), which is shipped inside the packages themselves.

## Termux interoperability

Code IDE invokes Termux through its documented external command interface. Termux itself is a separate application and is not bundled with Code IDE.
