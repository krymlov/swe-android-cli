# The app needs no rules of its own: nothing in it is found by its name at run time but what is kept already.
#  - swisseph.SwissephTest: classes with native methods keep their names (proguard-android-optimize.txt);
#  - enums read with valueOf(), R8 knows them (the same file);
#  - Room (MemoryDb_Impl), WorkManager (DownloadWorker), Compose: the rules come inside the libraries.
# A new rule needs a reason beside it. The whole set of a build: build/app/outputs/mapping/release/configuration.txt
