package citadel.game;

/** Where the mixed sound goes: Java Sound on a computer, AudioTrack on Android. */
interface SoundOut {

    /** 16 bit stereo, little endian; false when there is no output. */
    boolean open(int sampleRate, int bufferBytes);

    /** Writes the bytes, blocking while the output is full; that is what paces the mixing. */
    void write(byte[] data, int length);

    void close();

    /** No sound. */
    SoundOut NONE = new SoundOut() {
        @Override
        public boolean open(int sampleRate, int bufferBytes) {
            return false;
        }

        @Override
        public void write(byte[] data, int length) {
        }

        @Override
        public void close() {
        }
    };
}
