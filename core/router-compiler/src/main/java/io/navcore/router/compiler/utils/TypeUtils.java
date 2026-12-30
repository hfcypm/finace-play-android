/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.compiler.utils;

import io.navcore.router.facade.enums.TypeKind;

import javax.lang.model.element.Element;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

import static io.navcore.router.compiler.utils.Consts.BOOLEAN;
import static io.navcore.router.compiler.utils.Consts.BYTE;
import static io.navcore.router.compiler.utils.Consts.DOUBEL;
import static io.navcore.router.compiler.utils.Consts.FLOAT;
import static io.navcore.router.compiler.utils.Consts.INTEGER;
import static io.navcore.router.compiler.utils.Consts.LONG;
import static io.navcore.router.compiler.utils.Consts.PARCELABLE;
import static io.navcore.router.compiler.utils.Consts.SERIALIZABLE;
import static io.navcore.router.compiler.utils.Consts.SHORT;
import static io.navcore.router.compiler.utils.Consts.STRING;
import static io.navcore.router.compiler.utils.Consts.CHAR;

/**
 * Utils for type exchange
 *
 * @author zhilong <a href="mailto:zhilong.lzl@alibaba-inc.com">Contact me.</a>
 * @version 1.0
 * @since 2017/2/21 下午1:06
 
 *
 * NavCore 编译期处理模块：该类型参与路由/自动注入注解的扫描、元数据收集、校验或源码生成。处理器生成的 Root/Group/Syringe 必须遵循 core:router-api 的运行时接口与注册约定；本模块只在编译期运行，不属于应用运行时网络或业务逻辑。
 */
public class TypeUtils {

    private Types types;
    private TypeMirror parcelableType;
    private TypeMirror serializableType;

    public TypeUtils(Types types, Elements elements) {
        this.types = types;

        parcelableType = elements.getTypeElement(PARCELABLE).asType();
        serializableType = elements.getTypeElement(SERIALIZABLE).asType();
    }

    /**
     * Diagnostics out the true java type
     *
     * @param element Raw type
     * @return Type class of java
     */
    public int typeExchange(Element element) {
        TypeMirror typeMirror = element.asType();

        // Primitive
        if (typeMirror.getKind().isPrimitive()) {
            return element.asType().getKind().ordinal();
        }

        switch (typeMirror.toString()) {
            case BYTE:
                return TypeKind.BYTE.ordinal();
            case SHORT:
                return TypeKind.SHORT.ordinal();
            case INTEGER:
                return TypeKind.INT.ordinal();
            case LONG:
                return TypeKind.LONG.ordinal();
            case FLOAT:
                return TypeKind.FLOAT.ordinal();
            case DOUBEL:
                return TypeKind.DOUBLE.ordinal();
            case BOOLEAN:
                return TypeKind.BOOLEAN.ordinal();
            case CHAR:
                return TypeKind.CHAR.ordinal();
            case STRING:
                return TypeKind.STRING.ordinal();
            default:
                // Other side, maybe the PARCELABLE or SERIALIZABLE or OBJECT.
                if (types.isSubtype(typeMirror, parcelableType)) {
                    // PARCELABLE
                    return TypeKind.PARCELABLE.ordinal();
                } else if (types.isSubtype(typeMirror, serializableType)) {
                    // SERIALIZABLE
                    return TypeKind.SERIALIZABLE.ordinal();
                } else {
                    return TypeKind.OBJECT.ordinal();
                }
        }
    }
}
