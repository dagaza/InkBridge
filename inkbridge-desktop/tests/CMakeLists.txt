find_package(Qt${QT_MAJOR} COMPONENTS Test REQUIRED)

add_executable(test_packetdecoder test_packetdecoder.cpp ../packetdecoder.cpp)
# Links the real VirtualStylus against a fake uinput that records events, so
# no virtual device is created on the machine running the tests.
add_executable(test_virtualstylus test_virtualstylus.cpp
    ../virtualstylus.cpp ../virtualstylus.h
    ../pressuretranslator.cpp ../displayscreentranslator.cpp)

add_executable(test_wifidirectclient test_wifidirectclient.cpp
    ../wifidirectclient.cpp ../wifidirectclient.h ../packetdecoder.cpp)

add_executable(test_pressurecurve test_pressurecurve.cpp ../pressuretranslator.cpp)

foreach(name test_pressurecurve test_packetdecoder test_virtualstylus test_wifidirectclient)
    target_include_directories(${name} PRIVATE ${PROJECT_SOURCE_DIR})
    target_link_libraries(${name} PRIVATE ${QT_LIBS} Qt${QT_MAJOR}::Test)
    add_test(NAME ${name} COMMAND ${name})
    set_tests_properties(${name} PROPERTIES ENVIRONMENT "QT_QPA_PLATFORM=offscreen")
endforeach()
