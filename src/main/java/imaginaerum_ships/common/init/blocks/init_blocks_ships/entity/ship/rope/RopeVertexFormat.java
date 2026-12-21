
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;


final class RopeVertexFormat {

    static final int VERTEX_STRIDE =
            DefaultVertexFormat.BLOCK.getVertexSize()
                    / Integer.BYTES;

    static final int POSITION_OFFSET =
            DefaultVertexFormat.BLOCK.getOffset(
                    VertexFormatElement.POSITION
            ) / Integer.BYTES;

    static final int UV_OFFSET =
            DefaultVertexFormat.BLOCK.getOffset(
                    VertexFormatElement.UV0
            ) / Integer.BYTES;


    private RopeVertexFormat() {}
}
