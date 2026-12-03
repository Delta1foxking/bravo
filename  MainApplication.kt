override fun getPackages(): List<ReactPackage> =
    PackageList(this).packages.apply {
        add(SystemCommandPackage())
    }