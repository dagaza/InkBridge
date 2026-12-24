cmake_minimum_required(VERSION 3.16)

# Project Definition
project(InkBridge VERSION 1.1.1 LANGUAGES CXX C)

# -----------------------------------------------------------------------------
# 1. Project Configuration & C++20 Standard
# -----------------------------------------------------------------------------
set(CMAKE_AUTOUIC ON)
set(CMAKE_AUTOMOC ON)
set(CMAKE_AUTORCC ON)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# -----------------------------------------------------------------------------
# 2. Dependencies (Qt Quick + LibUSB + Network)
# -----------------------------------------------------------------------------
# Main.qml uses QtGraphicalEffects, which was removed in Qt 6, so a Qt 6 build
# compiles but cannot load its UI. Stay on Qt 5 until the QML is ported.
set(QT_MAJOR 5)
find_package(Qt5 COMPONENTS Quick Qml Core Gui Svg Widgets Network Bluetooth REQUIRED)
set(QT_LIBS Qt5::Quick Qt5::Qml Qt5::Core Qt5::Gui Qt5::Svg Qt5::Widgets Qt5::Network Qt5::Bluetooth)

find_package(PkgConfig REQUIRED)
pkg_check_modules(LIBUSB REQUIRED libusb-1.0)

# -----------------------------------------------------------------------------
# 3. Source Definitions
# -----------------------------------------------------------------------------
set(PROJECT_SOURCES
    # Core Application
    main.cpp
    
    # QML Bridge & Logic (Phase 5)
    backend.cpp
    backend.h
    
    # NEW: Networking (Phase 6)
    wificlient.cpp
    wificlient.h
    bluetoothserver.cpp
    bluetoothserver.h
    protocol.h

    # Logic (Preserved from Phase 3/4)
    accessory.cpp
    accessory.h
    packetdecoder.cpp
    packetdecoder.h
    debugflag.h
    linux-adk.cpp
    linux-adk.h
    virtualstylus.cpp
    virtualstylus.h
    displayscreentranslator.cpp
    displayscreentranslator.h
    pressuretranslator.cpp
    pressuretranslator.h
    filepermissionvalidator.cpp
    filepermissionvalidator.h
    
    # Resources
    assets.qrc
    Main.qml  # Included here so it shows up in IDEs
    
    # Legacy C Sources (Required for uinput injection)
    error.c
    error.h
    uinput.c
    uinput.h
    log.c
    log.h
)

add_executable(InkBridge ${PROJECT_SOURCES})

# -----------------------------------------------------------------------------
# 4. Linkage & Include Directories
# -----------------------------------------------------------------------------
target_include_directories(InkBridge PRIVATE
    ${LIBUSB_INCLUDE_DIRS}
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_definitions(InkBridge PRIVATE INKBRIDGE_VERSION="${PROJECT_VERSION}")

target_link_libraries(InkBridge PRIVATE
    ${QT_LIBS}
    ${LIBUSB_LIBRARIES}
    
)

if(LIBUSB_LDFLAGS)
    target_link_options(InkBridge PRIVATE ${LIBUSB_LDFLAGS})
endif()

# -----------------------------------------------------------------------------
# 5. Compiler Warnings
# -----------------------------------------------------------------------------
if(MSVC)
    target_compile_options(InkBridge PRIVATE /W4)
else()
    target_compile_options(InkBridge PRIVATE -Wall -Wextra -Wpedantic)
endif()

# -----------------------------------------------------------------------------
# 6. Installation & Deployment
# -----------------------------------------------------------------------------
# Tests: cmake -DBUILD_TESTING=ON, then ctest
include(CTest)
if(BUILD_TESTING)
    add_subdirectory(tests)
endif()

include(GNUInstallDirs)

install(TARGETS InkBridge
    RUNTIME DESTINATION ${CMAKE_INSTALL_BINDIR}
    BUNDLE DESTINATION .
)

# Standard Linux Desktop integrations
install(FILES assets/inkbridge.desktop DESTINATION ${CMAKE_INSTALL_DATADIR}/applications)
install(FILES assets/inkbridge.png DESTINATION ${CMAKE_INSTALL_DATADIR}/icons/hicolor/512x512/apps)
# udev only reads fixed locations, so this deliberately ignores the prefix's
# library directory (which may be lib64 or lib/x86_64-linux-gnu).
set(UDEV_RULES_DIR "lib/udev/rules.d" CACHE STRING "Where to install the udev rules")
install(FILES assets/70-inkbridge.rules DESTINATION ${UDEV_RULES_DIR})

# Run as root by the "Fix it" button. The policy names this exact path, and
# polkit only reads /usr/share, so both assume the /usr prefix.
install(PROGRAMS packaging/wifi-fix DESTINATION lib/inkbridge)
install(FILES packaging/com.github.dagaza.inkbridge.policy DESTINATION share/polkit-1/actions)

# Packages: cpack -G DEB, or cpack -G RPM
set(CPACK_PACKAGE_NAME "inkbridge")
set(CPACK_PACKAGE_CONTACT "Dan Zadobrischi <dan.zadobrischi@gmail.com>")
set(CPACK_PACKAGE_DESCRIPTION_SUMMARY "Use an Android device as a graphics tablet")
set(CPACK_PACKAGE_HOMEPAGE_URL "https://github.com/dagaza/InkBridge")
set(CPACK_PACKAGING_INSTALL_PREFIX "/usr")
set(CPACK_STRIP_FILES ON)

# Shared libraries are detected; QML modules are loaded at run time, so list them.
set(CPACK_DEBIAN_FILE_NAME DEB-DEFAULT)
set(CPACK_DEBIAN_PACKAGE_SHLIBDEPS ON)
set(CPACK_DEBIAN_PACKAGE_DEPENDS "qml-module-qtquick2, qml-module-qtquick-window2, qml-module-qtquick-controls2, qml-module-qtquick-templates2, qml-module-qtquick-layouts, qml-module-qtgraphicaleffects, libqt5svg5")
set(CPACK_DEBIAN_PACKAGE_RECOMMENDS "bluez, pkexec")
set(CPACK_DEBIAN_PACKAGE_SECTION "graphics")
set(CPACK_DEBIAN_PACKAGE_CONTROL_EXTRA
    "${CMAKE_CURRENT_SOURCE_DIR}/packaging/postinst;${CMAKE_CURRENT_SOURCE_DIR}/packaging/prerm")

set(CPACK_RPM_FILE_NAME RPM-DEFAULT)
set(CPACK_RPM_PACKAGE_LICENSE "AGPL-3.0-or-later")
set(CPACK_RPM_PACKAGE_REQUIRES "qt5-qtquickcontrols2, qt5-qtgraphicaleffects, qt5-qtsvg")
set(CPACK_RPM_POST_INSTALL_SCRIPT_FILE "${CMAKE_CURRENT_SOURCE_DIR}/packaging/postinst")
set(CPACK_RPM_PRE_UNINSTALL_SCRIPT_FILE "${CMAKE_CURRENT_SOURCE_DIR}/packaging/prerm")
set(CPACK_RPM_EXCLUDE_FROM_AUTO_FILELIST_ADDITION
    /usr/share/applications /usr/share/icons /usr/share/icons/hicolor
    /usr/share/icons/hicolor/512x512 /usr/share/icons/hicolor/512x512/apps
    /usr/lib/udev /usr/lib/udev/rules.d
    /usr/share/polkit-1 /usr/share/polkit-1/actions)
include(CPack)

add_custom_command(TARGET InkBridge POST_BUILD
    COMMAND ${CMAKE_COMMAND} -E copy_if_different
    ${CMAKE_CURRENT_SOURCE_DIR}/Main.qml
    $<TARGET_FILE_DIR:InkBridge>)


#    =============================================================================
# LINUX SYSTEM & Bluetooth NOTE
# =============================================================================
# Qt Bluetooth on Linux uses BlueZ under the hood. Make sure it's installed:
#
#   sudo apt install libbluetooth-dev bluetooth bluez
#
# The desktop machine's Bluetooth adapter must also be:
#   1. Enabled:       sudo systemctl start bluetooth
#   2. Powered on:    bluetoothctl power on
#   3. Paired with the Android device before first use
#      (pairing only needs to happen once)