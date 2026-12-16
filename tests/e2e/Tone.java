import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

/** Plays 440 Hz on the left and 880 Hz on the right. Run on the phone by sound.mjs. */
public class Tone {
    public static void main(String[] args) {
        int rate = 48000;
        short[] second = new short[rate * 2];
        for (int i = 0; i < rate; i++) {
            second[2 * i] = (short) (3277 * Math.sin(2 * Math.PI * 440 * i / rate));
            second[2 * i + 1] = (short) (3277 * Math.sin(2 * Math.PI * 880 * i / rate));
        }
        AudioTrack track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT, rate, AudioTrack.MODE_STREAM);
        track.play();
        for (int s = 0; s < Integer.parseInt(args[0]); s++) track.write(second, 0, second.length);
        track.stop();
        System.exit(0);
    }
}
