CC ?= gcc
PKGS := gtk+-3.0 libcurl jansson
CPPFLAGS += $(shell pkg-config --cflags $(PKGS))
CFLAGS += -std=c11 -O2 -Wall -Wextra -finput-charset=UTF-8 -fexec-charset=UTF-8
LDLIBS += $(shell pkg-config --libs $(PKGS)) -lm
ifeq ($(OS),Windows_NT)
TARGET := build/Nexo.exe
LDFLAGS += -mwindows
WINRES := build/windows-res.o
WINDRES ?= windres
else
TARGET := build/Nexo
endif
.PHONY: all clean test
all: $(TARGET)
build/resources.c: assets/resources.xml assets/theme.css assets/welcome.svg assets/logo.svg assets/nexo.ico
	mkdir -p build
	glib-compile-resources assets/resources.xml --sourcedir=assets --generate-source --target=$@
build/windows-res.o: assets/windows.rc assets/nexo.ico
	mkdir -p build
	$(WINDRES) -I assets assets/windows.rc -O coff -o $@
$(TARGET): main.c core.c core.h build/resources.c $(WINRES)
	$(CC) $(CPPFLAGS) $(CFLAGS) main.c core.c build/resources.c $(WINRES) $(LDFLAGS) $(LDLIBS) -o $@
test: $(TARGET)
	./$(TARGET) --self-test
clean:
	rm -rf build
