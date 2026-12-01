package peppa.core;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;

/**
 * Só um Peppa Client aberto por pasta de dados. Dois abertos ao mesmo tempo guardam o config.json
 * um por cima do outro, e o que tem a cópia mais velha apaga o que o outro salvou.
 */
public final class InstanceLock {
    private static FileChannel channel;
    private static FileLock lock;

    private InstanceLock() {}

    /** @return true se conseguiu a trava (nenhum outro launcher aberto nesta pasta) */
    public static synchronized boolean acquire(Dirs dirs) {
        if (lock != null) return true;
        try {
            Files.createDirectories(dirs.root);
            channel = FileChannel.open(dirs.root.resolve(".peppa.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                channel = null;
                return false;
            }
            return true;
        } catch (OverlappingFileLockException e) {
            return false;
        } catch (IOException e) {
            return true; // sem como travar (pasta só leitura?): não impede de abrir
        }
    }
}
