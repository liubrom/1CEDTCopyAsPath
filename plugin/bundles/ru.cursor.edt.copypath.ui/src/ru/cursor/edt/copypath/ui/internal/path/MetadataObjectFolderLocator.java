package ru.cursor.edt.copypath.ui.internal.path;

import com._1c.g5.v8.dt.metadata.mdclass.MdObject;
import org.eclipse.emf.ecore.EObject;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Поиск папок объекта метаданных по путям в файловой системе.
 */
public final class MetadataObjectFolderLocator
{

    private MetadataObjectFolderLocator()
    {
    }

    public static String locateObjectFolder(EObject eObject)
    {
        if (eObject == null)
        {
            return null;
        }
        return locateObjectFolderOnNode(eObject);
    }

    private static String locateObjectFolderOnNode(EObject eObject)
    {
        if (eObject == null)
        {
            return null;
        }
        String name = metadataObjectName(eObject);
        if (name == null || name.isBlank())
        {
            return null;
        }
        if (eObject instanceof com._1c.g5.v8.dt.metadata.mdclass.Subsystem
            && eObject.eContainer() instanceof com._1c.g5.v8.dt.metadata.mdclass.Subsystem parent)
        {
            String parentFolder = locateObjectFolder(parent);
            if (parentFolder == null)
            {
                return null;
            }
            String nestedFolder = Path.of(parentFolder, "Subsystems", name).toString();
            return isObjectRootFolder(nestedFolder, name) ? nestedFolder : null;
        }
        String fromStorage = EmfStorageRelativePath.topObjectFolderAbsolute(eObject);
        if (isObjectRootFolder(fromStorage, name))
        {
            return fromStorage;
        }
        String fromApi = PathResolver.objectFolderPath(eObject);
        return isObjectRootFolder(fromApi, name) ? fromApi : null;
    }

    static boolean isObjectRootFolder(String folderPath, String name)
    {
        return folderPath != null && name != null
            && Files.isRegularFile(Path.of(folderPath, name + ".mdo")); //$NON-NLS-1$
    }

    public static String metadataObjectName(EObject eObject)
    {
        if (eObject == null)
        {
            return null;
        }
        if (eObject instanceof MdObject mdObject)
        {
            return mdObject.getName();
        }
        return PathResolver.metadataObjectName(eObject);
    }

}
