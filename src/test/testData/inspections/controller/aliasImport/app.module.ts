import {Module} from '@nestjs/common';
import {UsersController as Ctrl} from './users.controller';

@Module({
    controllers: [Ctrl],
})
export class AppModule {}
