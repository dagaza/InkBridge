# Maintainer: Dan Zadobrischi <dan.zadobrischi@gmail.com>
pkgname=inkbridge
pkgver=1.1.0
pkgrel=1
pkgdesc="Use an Android device as a graphics tablet"
arch=('x86_64')
url="https://github.com/dagaza/InkBridge"
license=('AGPL-3.0-or-later')
depends=('qt5-base' 'qt5-declarative' 'qt5-quickcontrols2' 'qt5-graphicaleffects' 'qt5-svg' 'libusb'
         'qt5-connectivity') # AUR
makedepends=('cmake')
optdepends=('bluez: Bluetooth connections'
            'polkit: fix WiFi cards that lose the tablet')
source=("$pkgname-$pkgver.tar.gz::$url/archive/v$pkgver.tar.gz")
sha256sums=('SKIP') # Run updpkgsums before publishing to the AUR

build() {
    cmake -S "InkBridge-$pkgver/inkbridge-desktop" -B build \
        -DCMAKE_BUILD_TYPE=Release -DCMAKE_INSTALL_PREFIX=/usr -DBUILD_TESTING=OFF
    cmake --build build
}

package() {
    DESTDIR="$pkgdir" cmake --install build
}
