import {Module} from '@nestjs/common';
import {SHARED_CONTROLLERS} from './shared';

@Module({
    controllers: SHARED_CONTROLLERS,
})
export class AModule {}
