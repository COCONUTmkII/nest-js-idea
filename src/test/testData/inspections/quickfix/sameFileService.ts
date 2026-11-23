import { Injectable, Module } from '@nestjs/common';

@Module({
    imports: [],
})
export class AppModule {}

@Injectable()
export class My<caret>Service {}
