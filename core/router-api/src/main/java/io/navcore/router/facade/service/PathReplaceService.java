/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.facade.service;

import android.net.Uri;

import io.navcore.router.facade.template.IProvider;

/**
 * Preprocess your path
 *
 * @author Alex <a href="mailto:zhilong.liu@aliyun.com">Contact me.</a>
 * @version 1.0
 * @since 2016/12/9 16:48
 */
public interface PathReplaceService extends IProvider {

    /**
     * For normal path.
     *
     * @param path raw path
     */
    String forString(String path);

    /**
     * For uri type.
     *
     * @param uri raw uri
     */
    Uri forUri(Uri uri);
}
