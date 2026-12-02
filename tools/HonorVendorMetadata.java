import android.system.Os;
import android.system.StructStat;
import android.system.OsConstants;
import java.io.File;
import java.util.Arrays;
import android.util.Base64;
import org.json.JSONObject;

/** Read-only metadata capture from the unmodified vendor mount view. */
public final class HonorVendorMetadata {
    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("--tree")) { walk(args[1]); return; }
        for (String path : args) {
            StructStat stat = Os.lstat(path);
            Object mtime = stat.getClass().getField("st_mtim").get(stat);
            long seconds = mtime.getClass().getField("tv_sec").getLong(mtime);
            long nanos = mtime.getClass().getField("tv_nsec").getLong(mtime);
            JSONObject attributes = new JSONObject();
            for (String name : Os.listxattr(path)) {
                attributes.put(name, Base64.encodeToString(Os.getxattr(path, name), Base64.NO_WRAP));
            }
            JSONObject result = new JSONObject();
            result.put("path", path);
            result.put("uid", stat.st_uid);
            result.put("gid", stat.st_gid);
            result.put("mode", stat.st_mode);
            result.put("mtime_seconds", seconds);
            result.put("mtime_nanos", nanos);
            result.put("size", stat.st_size);
            result.put("nlink", stat.st_nlink);
            result.put("ino", stat.st_ino);
            result.put("dev", stat.st_dev);
            result.put("rdev", stat.st_rdev);
            result.put("xattrs", attributes);
            System.out.println(result.toString());
        }
    }
    private static void walk(String path) throws Exception {
        main(new String[]{path});
        if (OsConstants.S_ISDIR(Os.lstat(path).st_mode)) {
            String[] names = new File(path).list();
            if(names == null) throw new IllegalStateException("Cannot list " + path);
            Arrays.sort(names);
            for(String name : names) walk(path + "/" + name);
        }
    }
}
